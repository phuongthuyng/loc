package vn.loc.paymentgateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

final class SettlementViews {

    /** @param reason why a payout failed or was cancelled */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Summary(String id, UUID merchantId, LocalDate periodDate, SettlementStatus status, String reference, BigDecimal gross,
            BigDecimal fee, BigDecimal refund, BigDecimal adjustment, BigDecimal net, String currency, String toBank,
            String toAccountNo, String failureCode, OffsetDateTime paidAt) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Detail(Summary settlement, List<Settlement.Item> items, List<Settlement.Change> history) {
    }

    /** @param waitingForStatement paid orders that will follow once the bank statement shows them */
    record Upcoming(BigDecimal gross, BigDecimal fee, BigDecimal refund, BigDecimal adjustment, BigDecimal net,
            BigDecimal waitingForStatement, String currency) {
    }

    private SettlementViews() {
    }

    static Summary summary(Settlement s) {
        return new Summary(PublicId.SETTLEMENT.of(s.id()), s.merchantId(), s.periodDate(), s.status(), s.reference(), plain(s.gross()),
                plain(s.fee()), plain(s.refund()), plain(s.adjustment()), plain(s.net()), s.currency(), s.toBank(), s.toAccountNo(),
                s.failureCode(), s.paidAt());
    }

    static Upcoming upcoming(Settlement s, BigDecimal waiting) {
        return new Upcoming(plain(s.gross()), plain(s.fee()), plain(s.refund()), plain(s.adjustment()), plain(s.net()),
                plain(waiting), s.currency());
    }

    private static BigDecimal plain(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.UNNECESSARY);
    }
}
