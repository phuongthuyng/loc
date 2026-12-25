package vn.loc.dispute;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.dispute.Dispute.Author;
import vn.loc.dispute.Dispute.Outcome;
import vn.loc.dispute.Dispute.Reason;
import vn.loc.dispute.Dispute.Status;
import vn.loc.shared.ApiException;
import vn.loc.staff.Approval;
import vn.loc.staff.ApprovalHandler;
import vn.loc.staff.Approvals;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;
import vn.loc.transaction.TransactionStatus;
import vn.loc.transaction.TransferLookup;
import vn.loc.transaction.TransferReversal;

/** Employees look into a transfer. Money only goes back after a second person agrees, with an opposite journal entry. */
@Service
class Disputes implements ApprovalHandler {

    record Detail(Dispute dispute, String transferReference, TransactionStatus transferStatus, List<Dispute.Message> messages) {
    }

    record CaseDetail(Dispute.Case dispute, List<Dispute.Message> messages) {
    }

    private static final String REVERSAL = "TRANSFER_REVERSAL";
    private static final String DISPUTE = "DISPUTE";
    /** For the customer to send evidence, and later to disagree with the answer. */
    private static final Duration CUSTOMER_TIME = Duration.ofDays(7);

    private final DisputeStore disputes;
    private final TransferLookup transfers;
    private final TransferReversal reversal;
    private final Approvals approvals;
    private final AuditLog audit;

    Disputes(DisputeStore disputes, TransferLookup transfers, TransferReversal reversal, Approvals approvals, AuditLog audit) {
        this.disputes = disputes;
        this.transfers = transfers;
        this.reversal = reversal;
        this.approvals = approvals;
        this.audit = audit;
    }

    @Transactional
    public Detail open(UUID userId, UUID transferId, Reason reason, String text) {
        TransferLookup.Summary transfer = transfers.find(transferId).filter(t -> t.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "transfer_not_found", "No transfer has this id"));
        if (transfer.status() == TransactionStatus.FAILED || transfer.status() == TransactionStatus.REVERSED) {
            throw new ApiException(HttpStatus.CONFLICT, "transfer_not_disputable", "The money of this transfer is already back");
        }
        UUID id = UUID.randomUUID();
        if (!disputes.insert(id, transferId, userId, reason)) {
            throw new ApiException(HttpStatus.CONFLICT, "dispute_open", "This transfer already has an open dispute");
        }
        disputes.addMessage(id, Author.CUSTOMER, null, Status.OPEN, text);
        return detail(id);
    }

    /** More evidence, or the customer does not agree with the answer. */
    @Transactional
    public Detail reply(UUID userId, UUID id, String text) {
        Dispute dispute = ofUserForUpdate(userId, id);
        if (dispute.status() != Status.EVIDENCE_REQUIRED && dispute.status() != Status.RESOLVED
                || dispute.outcome() == Outcome.REVERSED) {
            throw wrongStatus(dispute);
        }
        move(dispute, Status.UNDER_REVIEW, null, dispute.assignedTo(), Author.CUSTOMER, null, text);
        return detail(id);
    }

    @Transactional
    public Detail accept(UUID userId, UUID id) {
        Dispute dispute = ofUserForUpdate(userId, id);
        move(dispute, Status.CLOSED, dispute.outcome(), dispute.assignedTo(), Author.CUSTOMER, null, "Agreed with the answer");
        return detail(id);
    }

    List<Dispute> ofUser(UUID userId) {
        return disputes.ofUser(userId);
    }

    Detail detailOfUser(UUID userId, UUID id) {
        disputes.find(id).filter(d -> d.userId().equals(userId)).orElseThrow(Disputes::notFound);
        return detail(id);
    }

    List<Dispute.Case> cases(boolean closed, int limit) {
        return disputes.cases(closed, limit);
    }

    CaseDetail caseOf(UUID id) {
        return new CaseDetail(disputes.findCase(id).orElseThrow(Disputes::notFound), disputes.messages(id));
    }

    Detail detail(UUID id) {
        Dispute dispute = disputes.find(id).orElseThrow(Disputes::notFound);
        TransferLookup.Summary transfer = transfers.find(dispute.transactionId()).orElseThrow();
        return new Detail(dispute, transfer.reference(), transfer.status(), disputes.messages(id));
    }

    @Transactional
    public Detail take(Staff staff, UUID id) {
        Dispute dispute = lock(id);
        requireStatus(dispute, Status.OPEN);
        return byStaff(staff, dispute, Status.UNDER_REVIEW, null, "An employee is looking into it");
    }

    @Transactional
    public Detail askForEvidence(Staff staff, UUID id, String question) {
        return byStaff(staff, lock(id), Status.EVIDENCE_REQUIRED, null, question);
    }

    @Transactional
    public Detail reject(Staff staff, UUID id, String reason) {
        Dispute dispute = lock(id);
        requireStatus(dispute, Status.UNDER_REVIEW);
        return byStaff(staff, dispute, Status.RESOLVED, Outcome.REJECTED, reason);
    }

    /** Money that has gone to another bank cannot be taken back here. Only its statement can show that it never left. */
    @Transactional
    public Approval proposeReversal(Staff staff, UUID id, String reason) {
        Dispute dispute = lock(id);
        requireStatus(dispute, Status.UNDER_REVIEW);
        TransferLookup.Summary transfer = transfers.find(dispute.transactionId()).orElseThrow();
        if (!transfer.internal() || transfer.status() != TransactionStatus.SUCCEEDED) {
            throw new ApiException(HttpStatus.CONFLICT, "transfer_not_reversible",
                    "Only a finished transfer between two accounts at Lộc can be reversed");
        }
        Approval approval = approvals.request(staff, REVERSAL, DISPUTE, id, reason, Map.of("transfer", transfer.reference(), "amount", transfer.money().amount().toPlainString()));
        byStaff(staff, dispute, Status.WAITING_APPROVAL, null, "A second employee is checking the answer");
        return approval;
    }

    @Override
    public Set<String> actions() {
        return Set.of(REVERSAL);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, String> approved(Approval approval, Staff approver) {
        Dispute dispute = lock(approval.targetId());
        reversal.reverse(dispute.transactionId(), DISPUTE);
        move(dispute, Status.RESOLVED, Outcome.REVERSED, dispute.assignedTo(), Author.STAFF, approver.id(), "The transfer was reversed");
        return Map.of();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void notApproved(Approval approval) {
        Dispute dispute = lock(approval.targetId());
        move(dispute, Status.UNDER_REVIEW, null, dispute.assignedTo(), Author.SYSTEM, null, "An employee is looking into it again");
    }

    /** Without an answer the review goes on, and a result nobody disagreed with is final. */
    @Transactional
    public void expire(UUID id) {
        Dispute dispute = lock(id);
        if (dispute.dueAt() == null || dispute.dueAt().isAfter(OffsetDateTime.now())) {
            return;
        }
        if (dispute.status() == Status.EVIDENCE_REQUIRED) {
            move(dispute, Status.UNDER_REVIEW, null, dispute.assignedTo(), Author.SYSTEM, null, "No evidence came within 7 days");
        } else {
            move(dispute, Status.CLOSED, dispute.outcome(), dispute.assignedTo(), Author.SYSTEM, null, "Closed after 7 days");
        }
    }

    private Detail byStaff(Staff staff, Dispute dispute, Status to, Outcome outcome, String text) {
        move(dispute, to, outcome, staff.id(), Author.STAFF, staff.id(), text);
        audit.byStaff(staff, "DISPUTE_" + to, DISPUTE, dispute.id(), text, Map.of("status", dispute.status()), Map.of("status", to));
        return detail(dispute.id());
    }

    private void move(Dispute dispute, Status to, Outcome outcome, UUID assignedTo, Author author, UUID staffId, String text) {
        if (!dispute.status().canMoveTo(to)) {
            throw wrongStatus(dispute);
        }
        boolean waitsForCustomer = to == Status.EVIDENCE_REQUIRED || to == Status.RESOLVED;
        disputes.move(dispute.id(), to, outcome, assignedTo, waitsForCustomer ? OffsetDateTime.now().plus(CUSTOMER_TIME) : null);
        disputes.addMessage(dispute.id(), author, staffId, to, text);
    }

    private Dispute lock(UUID id) {
        return disputes.findForUpdate(id).orElseThrow(Disputes::notFound);
    }

    private Dispute ofUserForUpdate(UUID userId, UUID id) {
        return disputes.findForUpdate(id).filter(d -> d.userId().equals(userId)).orElseThrow(Disputes::notFound);
    }

    private static void requireStatus(Dispute dispute, Status status) {
        if (dispute.status() != status) {
            throw wrongStatus(dispute);
        }
    }

    private static ApiException wrongStatus(Dispute dispute) {
        return new ApiException(HttpStatus.CONFLICT, "dispute_status_invalid", "The dispute is " + dispute.status());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "dispute_not_found", "No dispute has this id");
    }
}
