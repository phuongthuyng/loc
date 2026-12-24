package vn.loc.reconciliation;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.bank.Bank;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler.Outcome;
import vn.loc.bank.BankOrderHandler.Source;
import vn.loc.bank.BankOrders;
import vn.loc.bank.BankReply;
import vn.loc.reconciliation.Item.Resolution;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.staff.Approval;
import vn.loc.staff.ApprovalHandler;
import vn.loc.staff.Approvals;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;
import vn.loc.transaction.TransferReversal;

/** One person proposes how to settle an open item, another one approves, and only then an entry is written. */
@Service
class Resolutions implements ApprovalHandler {

    private static final String FIX = "RECONCILIATION_FIX";
    private static final String ITEM = "RECONCILIATION_ITEM";

    private final ItemStore items;
    private final BankOrders orders;
    private final Bank bank;
    private final Clearing clearing;
    private final TransferReversal reversal;
    private final Approvals approvals;
    private final AuditLog audit;
    private final TransactionTemplate transaction;

    Resolutions(ItemStore items, BankOrders orders, Bank bank, Clearing clearing, TransferReversal reversal, Approvals approvals,
            AuditLog audit, TransactionTemplate transaction) {
        this.items = items;
        this.orders = orders;
        this.bank = bank;
        this.clearing = clearing;
        this.reversal = reversal;
        this.approvals = approvals;
        this.audit = audit;
        this.transaction = transaction;
    }

    @Transactional
    public Approval propose(Staff staff, UUID id, Resolution resolution, String reason) {
        Item item = open(id);
        if (!item.allowed().contains(resolution)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "resolution_invalid", "Possible here: " + item.allowed());
        }
        return approvals.request(staff, FIX, ITEM, id, reason, Map.of("resolution", resolution.name(), "result", item.result().name(),
                "reference", item.reference(), "ledgerAmount", String.valueOf(item.ledgerAmount()),
                "providerAmount", String.valueOf(item.providerAmount())));
    }

    @Transactional
    public void note(Staff staff, UUID id, String note) {
        Item item = open(id);
        items.setNote(id, note);
        audit.byStaff(staff, "RECONCILIATION_NOTE", ITEM, id, note, null, Map.of("reference", item.reference()));
    }

    /** Not in one transaction, because the bank may take a while to answer. */
    BankReply.Result askBank(Staff staff, UUID id) {
        Item item = items.open().stream().filter(i -> i.id().equals(id) && i.result() == Item.Result.NO_ANSWER).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "item_not_waiting", "This item does not wait for the bank"));
        transaction.executeWithoutResult(status ->
                audit.byStaff(staff, "ASKED_BANK", ITEM, id, null, null, Map.of("reference", item.reference())));
        return bank.ask(order(item));
    }

    @Override
    public Set<String> actions() {
        return Set.of(FIX);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, String> approved(Approval approval, Staff approver) {
        Item item = open(approval.targetId());
        Resolution resolution = Resolution.valueOf(approval.details().get("resolution"));
        switch (resolution) {
            case REVERSE -> reversal.reverse(item.referenceId(), "RECONCILIATION");
            case MARK_FAILED -> requireApplied(orders.apply(order(item).handler(), item.referenceId(),
                    new BankReply(BankReply.Result.REJECTED, null, "NOT_ON_STATEMENT"), Source.BANK_STATEMENT));
            case BOOK_DIFFERENCE -> bookDifference(item);
            case CLEARED_LATER -> throw new IllegalStateException("nobody can ask for " + resolution);
        }
        items.resolve(item.id(), resolution, approver.id());
        return Map.of();
    }

    private void bookDifference(Item item) {
        switch (item.result()) {
            case BANK_ONLY -> clearing.bookUnexplained(item);
            case LEDGER_ONLY -> clearing.clear(BankSide.valueOf(item.referenceType()), item.referenceId(), item.ledgerMoney(),
                    new Money(BigDecimal.ZERO, item.currency()));
            case AMOUNT_DIFFERS -> {
                BankOrders.Found order = order(item);
                requireApplied(orders.apply(order.handler(), order.id(),
                        new BankReply(BankReply.Result.SUCCEEDED, null, null), Source.BANK_STATEMENT));
                clearing.clear(BankSide.valueOf(item.referenceType()), order.id(), item.ledgerMoney(), item.providerMoney());
                order.handler().matched(order.id());
            }
            default -> throw new IllegalStateException(item.result() + " has no difference to book");
        }
    }

    private static void requireApplied(Outcome outcome) {
        if (outcome == Outcome.NEEDS_REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "order_already_final", "The order already has a different final result");
        }
    }

    private Item open(UUID id) {
        Item item = items.findForUpdate(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "item_not_found", "No reconciliation item has this id"));
        if (item.resolvedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "item_closed", "This item is already settled");
        }
        return item;
    }

    private BankOrders.Found order(Item item) {
        return orders.find(BankOrder.Kind.valueOf(item.referenceType()), item.referenceId());
    }
}
