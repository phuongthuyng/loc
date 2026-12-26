package vn.loc.shared;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;
import org.springframework.http.HttpStatus;

/** An amount with its currency, always kept at the number of decimals that currency has. */
public record Money(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency) {

    public static final String VND = "VND";

    public Money {
        int decimals = Currency.getInstance(currency).getDefaultFractionDigits();
        try {
            amount = amount.setScale(decimals, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID,
                    currency + " allows " + decimals + " decimals");
        }
    }

    public static Money vnd(BigDecimal amount) {
        return new Money(amount, VND);
    }

    public static Money vnd(long amount) {
        return vnd(BigDecimal.valueOf(amount));
    }

    /** 3.500.000đ, or 100,00 USD for other currencies. */
    public String inVietnamese() {
        NumberFormat format = NumberFormat.getInstance(Locale.of("vi", "VN"));
        format.setMinimumFractionDigits(amount.scale());
        return format.format(amount) + (VND.equals(currency) ? "đ" : " " + currency);
    }

    public Money plus(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("cannot add " + other.currency + " to " + currency);
        }
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("cannot subtract " + other.currency + " from " + currency);
        }
        return new Money(amount.subtract(other.amount), currency);
    }
}
