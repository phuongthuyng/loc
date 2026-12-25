package vn.loc.paymentgateway;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.paymentgateway.Merchants.Status;
import vn.loc.shared.ApiException;
import vn.loc.shared.Names;
import vn.loc.staff.Approval;
import vn.loc.staff.ApprovalHandler;
import vn.loc.staff.Approvals;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;

/** Decides about shops. One reviewer opens a shop, but closing one that already takes payments needs two people. */
@Service
class MerchantReviews implements ApprovalHandler {

    private static final String SUSPEND = "MERCHANT_SUSPENSION";
    private static final String REACTIVATE = "MERCHANT_REACTIVATION";
    private static final String MERCHANT = "MERCHANT";

    private final Merchants merchants;
    private final Approvals approvals;
    private final AuditLog audit;

    MerchantReviews(Merchants merchants, Approvals approvals, AuditLog audit) {
        this.merchants = merchants;
        this.approvals = approvals;
        this.audit = audit;
    }

    @Transactional
    public Merchant approve(Staff staff, UUID merchantId) {
        return move(staff, complete(merchantId), Status.ACTIVE, null);
    }

    /** Stands in for the reviewer when somebody tries the product. The application still has to be complete. */
    @Transactional
    public void approveDemo(UUID merchantId) {
        Merchant merchant = complete(merchantId);
        merchants.setStatus(merchantId, Status.ACTIVE, null);
        audit.bySystem("MERCHANT_" + Status.ACTIVE, MERCHANT, merchantId, "Demo", Map.of("status", merchant.status()),
                Map.of("status", Status.ACTIVE));
    }

    @Transactional
    public Merchant requestChanges(Staff staff, UUID merchantId, String note) {
        return move(staff, waiting(merchantId), Status.CHANGES_REQUESTED, note);
    }

    @Transactional
    public Merchant reject(Staff staff, UUID merchantId, String note) {
        return move(staff, waiting(merchantId), Status.REJECTED, note);
    }

    @Transactional
    public Approval requestSuspension(Staff staff, UUID merchantId, String reason) {
        return request(staff, SUSPEND, merchantId, Status.ACTIVE, reason);
    }

    @Transactional
    public Approval requestReactivation(Staff staff, UUID merchantId, String reason) {
        return request(staff, REACTIVATE, merchantId, Status.SUSPENDED, reason);
    }

    /** What still stands in the way of an approval. */
    static List<String> missing(Merchant merchant) {
        List<String> missing = new ArrayList<>();
        if (merchant.taxCode() == null) {
            missing.add("taxCode");
        }
        if (merchant.representative() == null) {
            missing.add("representative");
        }
        if (merchant.payoutBank() == null) {
            missing.add("payoutAccount");
        } else if (merchant.representative() != null && !Names.same(merchant.representative(), merchant.payoutAccountName())) {
            missing.add("payoutAccountName");
        }
        return missing;
    }

    @Override
    public Set<String> actions() {
        return Set.of(SUSPEND, REACTIVATE);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, String> approved(Approval approval, Staff approver) {
        boolean suspend = approval.action().equals(SUSPEND);
        Merchant merchant = inStatus(approval.targetId(), suspend ? Status.ACTIVE : Status.SUSPENDED);
        move(approver, merchant, suspend ? Status.SUSPENDED : Status.ACTIVE, approval.reason());
        return Map.of();
    }

    private Approval request(Staff staff, String action, UUID merchantId, Status required, String reason) {
        Merchant merchant = inStatus(merchantId, required);
        return approvals.request(staff, action, MERCHANT, merchantId, reason, Map.of("name", merchant.name()));
    }

    private Merchant move(Staff staff, Merchant merchant, Status to, String note) {
        merchants.setStatus(merchant.id(), to, note);
        audit.byStaff(staff, "MERCHANT_" + to, MERCHANT, merchant.id(), note,
                Map.of("status", merchant.status()), Map.of("status", to));
        return merchants.get(merchant.id());
    }

    private Merchant complete(UUID id) {
        Merchant merchant = waiting(id);
        List<String> missing = missing(merchant);
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "application_incomplete", "Not in order: " + String.join(", ", missing));
        }
        return merchant;
    }

    private Merchant waiting(UUID id) {
        return inStatus(id, Status.PENDING_REVIEW);
    }

    private Merchant inStatus(UUID id, Status required) {
        if (merchants.find(id).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "merchant_not_found", "No shop has this id");
        }
        Merchant merchant = merchants.getForUpdate(id);
        if (merchant.status() != required) {
            throw new ApiException(HttpStatus.CONFLICT, "merchant_status_invalid", "The shop is " + merchant.status());
        }
        return merchant;
    }
}
