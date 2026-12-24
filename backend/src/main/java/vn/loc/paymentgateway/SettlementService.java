package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler;
import vn.loc.bank.BankReply;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.paymentgateway.Settlement.Entry;
import vn.loc.paymentgateway.Settlement.SourceType;
import vn.loc.reconciliation.ReconciliationResults;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;

/** Pays shops what they earned. The money stays on hold in the shop's wallet until the bank says it has arrived. */
@Service
class SettlementService implements BankOrderHandler {

    private static final String PURPOSE = "SETTLEMENT";
    private static final int MAX_RETRIES = 3;
    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final SettlementStore settlements;
    private final Merchants merchants;
    private final Ledger ledger;
    private final ReconciliationResults reconciliation;
    private final GatewayEvents events;
    private final GatewayProperties properties;

    SettlementService(SettlementStore settlements, Merchants merchants, Ledger ledger, ReconciliationResults reconciliation,
            GatewayEvents events, GatewayProperties properties) {
        this.settlements = settlements;
        this.merchants = merchants;
        this.ledger = ledger;
        this.reconciliation = reconciliation;
        this.events = events;
        this.properties = properties;
    }

    /** Closes one day of one shop. When refunds are larger than sales nothing is sent and the next day starts below zero. */
    @Transactional
    public void close(UUID merchantId, ReconciliationResults.ClosedDay day) {
        Merchant merchant = merchants.getForUpdate(merchantId);
        if (settlements.exists(merchantId, day.date())) {
            return;
        }
        List<Entry> sources = settlements.collect(merchantId, day.until());
        Settlement draft = total(merchantId, day.date(), sources);
        if (draft.net().signum() <= 0) {
            return;
        }
        settlements.insert(draft, sources);
        if (draft.net().compareTo(properties.autoPayoutBelow()) < 0 && !hasMismatch(merchantId)) {
            send(draft, merchant, null);
        }
    }

    static Settlement total(UUID merchantId, LocalDate date, List<Entry> sources) {
        BigDecimal gross = sum(sources, SourceType.PAYMENT, Entry::amount);
        BigDecimal fee = sum(sources, SourceType.PAYMENT, Entry::fee);
        BigDecimal refund = sum(sources, SourceType.REFUND, Entry::amount);
        BigDecimal adjustment = sum(sources, SourceType.ADJUSTMENT, Entry::amount);
        return new Settlement(UUID.randomUUID(), merchantId, date, SettlementStatus.CALCULATED, gross, fee, refund, adjustment,
                gross.subtract(fee).subtract(refund).add(adjustment), Money.VND, Crypto.newReference("ST"), null, null, null, null, 0,
                null, null, OffsetDateTime.now());
    }

    private static BigDecimal sum(List<Entry> sources, SourceType type, Function<Entry, BigDecimal> field) {
        return sources.stream().filter(s -> s.type() == type).map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Approves a payout and hands it to the bank. The caller has checked who may do that. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Settlement send(Settlement settlement, Merchant merchant, UUID staffId) {
        boolean again = settlement.status() == SettlementStatus.FAILED;
        Settlement approved = settlements.move(settlement, SettlementStatus.APPROVED, null, staffId);
        if (!ledger.tryHold(reference(settlement), merchant.walletAccountId(), settlement.money())) {
            // Refunds have used the money since the day was closed.
            return cancel(approved, "WALLET_INSUFFICIENT", staffId);
        }
        Settlement prepared = settlements.prepare(approved, again ? Crypto.newReference("ST") : approved.reference(),
                Merchants.payoutAccount(merchant));
        events.settlementRequested(prepared.id());
        return settlements.move(prepared, SettlementStatus.PROCESSING, null, staffId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Settlement cancel(Settlement settlement, String reason, UUID staffId) {
        settlements.releaseItems(settlement.id());
        return settlements.move(settlement, SettlementStatus.CANCELLED, reason, staffId);
    }

    private boolean hasMismatch(UUID merchantId) {
        return settlements.ownsAny(merchantId, reconciliation.openOrders(Reference.Type.PAYMENT_ATTEMPT),
                reconciliation.openOrders(Reference.Type.REFUND), reconciliation.openOrders(Reference.Type.SETTLEMENT));
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.SETTLEMENT;
    }

    @Override
    public String requestedEvent() {
        return GatewayEvents.SETTLEMENT_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout(), RETRYING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        Settlement s = settlements.find(id).orElseThrow();
        return BankOrder.payout(s.reference(), s.money(), s.toBank(), s.toAccountNo(), s.toName());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        Settlement s = settlements.findForUpdate(id).orElseThrow();
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(s);
            case REJECTED -> fail(s, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case ACCEPTED -> s.status() == SettlementStatus.RETRYING ? move(s, SettlementStatus.PROCESSING) : Outcome.IGNORED;
            case NO_ANSWER -> s.status() == SettlementStatus.PROCESSING || s.status() == SettlementStatus.RETRYING
                    ? move(s, SettlementStatus.UNKNOWN) : Outcome.IGNORED;
            case NOT_FOUND -> {
                if (s.status() != SettlementStatus.UNKNOWN) {
                    yield Outcome.IGNORED;
                }
                yield s.retryCount() < MAX_RETRIES ? move(s, SettlementStatus.RETRYING) : fail(s, "NEVER_RECEIVED");
            }
        };
    }

    private Outcome succeed(Settlement s) {
        if (!s.status().isOpen()) {
            return s.status() == SettlementStatus.PAID ? Outcome.IGNORED : needsReview(s, "SUCCEEDED");
        }
        ledger.capture(reference(s), PURPOSE, List.of(
                Posting.debit(merchants.get(s.merchantId()).walletAccountId(), s.money()),
                Posting.credit(ledger.systemAccount(AccountKind.BANK_PAYABLE, s.currency()), s.money())));
        settlements.move(s, SettlementStatus.PAID, null, null);
        events.settlement(GatewayEvents.SETTLEMENT_PAID, s, SettlementStatus.PAID);
        return Outcome.APPLIED;
    }

    private Outcome fail(Settlement s, String failureCode) {
        if (!s.status().isOpen()) {
            return s.status() == SettlementStatus.PAID ? needsReview(s, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(reference(s));
        settlements.move(s, SettlementStatus.FAILED, failureCode, null);
        events.settlement(GatewayEvents.SETTLEMENT_FAILED, s, SettlementStatus.FAILED);
        return Outcome.APPLIED;
    }

    private Outcome move(Settlement s, SettlementStatus to) {
        settlements.move(s, to, null, null);
        return Outcome.APPLIED;
    }

    private static Outcome needsReview(Settlement s, String bankSays) {
        log.error("Settlement {} is {} but the bank says {}", s.reference(), s.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }

    private static Reference reference(Settlement s) {
        return new Reference(Reference.Type.SETTLEMENT, s.id());
    }
}
