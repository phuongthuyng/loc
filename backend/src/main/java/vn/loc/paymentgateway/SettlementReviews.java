package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.paymentgateway.Merchants.Status;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.staff.Approval;
import vn.loc.staff.ApprovalHandler;
import vn.loc.staff.Approvals;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;

/** What employees decide about payouts. */
@Service
class SettlementReviews implements ApprovalHandler {

    private static final String PAYOUT = "SETTLEMENT_PAYOUT";
    private static final String ADJUST = "SETTLEMENT_ADJUSTMENT";
    private static final String SETTLEMENT = "SETTLEMENT";
    private static final String ADJUSTMENT = "ADJUSTMENT";

    private final SettlementStore settlements;
    private final SettlementService service;
    private final Merchants merchants;
    private final Ledger ledger;
    private final Approvals approvals;
    private final AuditLog audit;

    SettlementReviews(SettlementStore settlements, SettlementService service, Merchants merchants, Ledger ledger,
            Approvals approvals, AuditLog audit) {
        this.settlements = settlements;
        this.service = service;
        this.merchants = merchants;
        this.ledger = ledger;
        this.approvals = approvals;
        this.audit = audit;
    }

    @Transactional
    public Settlement hold(Staff staff, UUID id, String reason) {
        return change(staff, lock(id), SettlementStatus.HELD, s -> settlements.move(s, SettlementStatus.HELD, reason, staff.id()), reason);
    }

    @Transactional
    public Settlement cancel(Staff staff, UUID id, String reason) {
        return change(staff, lock(id), SettlementStatus.CANCELLED, s -> service.cancel(s, reason, staff.id()), reason);
    }

    private Settlement change(Staff staff, Settlement before, SettlementStatus to, UnaryOperator<Settlement> work, String reason) {
        requireMove(before, to);
        Settlement after = work.apply(before);
        audit.byStaff(staff, "SETTLEMENT_" + after.status(), SETTLEMENT, before.id(), reason,
                Map.of("status", before.status()), Map.of("status", after.status()));
        return after;
    }

    /** For a payout that is large, on hold, has a mismatch or was refused by the bank. */
    @Transactional
    public Approval requestPayout(Staff staff, UUID id, String reason) {
        Settlement settlement = lock(id);
        requireMove(settlement, SettlementStatus.APPROVED);
        return approvals.request(staff, PAYOUT, SETTLEMENT, id, reason, payoutDetails(settlement, merchants.get(settlement.merchantId())));
    }

    /** @param amount below zero takes money from the shop */
    @Transactional
    public Approval requestAdjustment(Staff staff, UUID merchantId, BigDecimal amount, String reason) {
        Merchant merchant = merchants.find(merchantId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "merchant_not_found", "No shop has this id"));
        return approvals.request(staff, ADJUST, "MERCHANT", merchantId, reason,
                Map.of("name", merchant.name(), "amount", Money.vnd(amount).amount().toPlainString()));
    }

    @Override
    public Set<String> actions() {
        return Set.of(PAYOUT, ADJUST);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, String> approved(Approval approval, Staff approver) {
        if (approval.action().equals(ADJUST)) {
            adjust(approval);
            return Map.of();
        }
        Settlement settlement = lock(approval.targetId());
        requireMove(settlement, SettlementStatus.APPROVED);
        Merchant merchant = merchants.getForUpdate(settlement.merchantId());
        if (!payoutDetails(settlement, merchant).equals(approval.details())) {
            throw new ApiException(HttpStatus.CONFLICT, "payout_account_changed", "The shop changed its account after the request");
        }
        return Map.of("status", service.send(settlement, merchant, approver.id()).status().name());
    }

    /** Lộc pays a correction from its own fees, and a deduction goes back to them. */
    private void adjust(Approval approval) {
        Money money = Money.vnd(new BigDecimal(approval.details().get("amount")));
        UUID wallet = merchants.get(approval.targetId()).walletAccountId();
        UUID fees = ledger.systemAccount(AccountKind.FEE_REVENUE, money.currency());
        boolean toShop = money.amount().signum() > 0;
        Money size = new Money(money.amount().abs(), money.currency());
        ledger.lock(List.of(wallet, fees));
        if (!toShop && ledger.balance(wallet).available().amount().compareTo(size.amount()) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "wallet_insufficient", "The shop's wallet does not have enough money");
        }
        UUID id = UUID.randomUUID();
        settlements.insertAdjustment(id, approval.targetId(), money.amount(), approval.reason(), approval.id());
        ledger.post(new Reference(Reference.Type.ADJUSTMENT, id), ADJUSTMENT, List.of(
                Posting.debit(toShop ? fees : wallet, size), Posting.credit(toShop ? wallet : fees, size)));
    }

    private static Map<String, String> payoutDetails(Settlement settlement, Merchant merchant) {
        if (merchant.status() != Status.ACTIVE || merchant.payoutBank() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "merchant_not_payable", "The shop is not active or has no payout account");
        }
        return Map.of("name", merchant.name(), "amount", settlement.money().amount().toPlainString(),
                "bank", merchant.payoutBank(), "accountNo", merchant.payoutAccountNo(), "accountName", merchant.payoutAccountName());
    }

    private Settlement lock(UUID id) {
        return settlements.findForUpdate(id).orElseThrow(PublicId.SETTLEMENT::notFound);
    }

    private static void requireMove(Settlement settlement, SettlementStatus to) {
        if (!settlement.status().canMoveTo(to)) {
            throw new ApiException(HttpStatus.CONFLICT, "settlement_status_invalid", "The settlement is " + settlement.status());
        }
    }
}
