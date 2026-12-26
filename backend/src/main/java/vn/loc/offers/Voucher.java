package vn.loc.offers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;
import vn.loc.shared.Money;
import vn.loc.shared.Names;
import vn.loc.wallet.PaySource;

/**
 * @param amount  a fixed amount, or null when {@code percent} is used
 * @param source  the only source it works with, or null
 * @param shops   a pattern for shop names without accents, or null for every shop
 */
record Voucher(String code, Offers.Scope scope, Kind kind, String title, String description, BigDecimal amount, BigDecimal percent,
        BigDecimal maxAmount, BigDecimal minPayment, PaySource source, String shops, boolean onceAMonth) {

    enum Kind {
        OFF, CASHBACK
    }

    boolean fits(Offers.Purchase purchase) {
        return scope == purchase.scope() && purchase.money().amount().compareTo(minPayment) >= 0
                && (source == null || source == purchase.source())
                && (shops == null || Pattern.compile(shops.replace("\\m", "\\b").replace("\\M", "\\b"))
                        .matcher(Names.plain(purchase.receiver())).find());
    }

    Money worth(Money payment) {
        BigDecimal worth = amount != null ? amount
                : payment.amount().multiply(percent).divide(BigDecimal.valueOf(100), payment.amount().scale(), RoundingMode.DOWN);
        return new Money(maxAmount == null ? worth : worth.min(maxAmount), payment.currency());
    }
}
