package vn.loc.billing;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import vn.loc.shared.Vietnam;

/** Every customer code has the bill its test gave it. */
@TestComponent
@Primary
public class FakeBills implements BillSource {

    private final Map<String, Bill> bills = new ConcurrentHashMap<>();

    /** A bill of this month that is due in some days. */
    public void issue(String customerCode, long amount, int daysToPay) {
        bills.put(customerCode, new Bill("NGUYEN MINH ANH", Vietnam.today().withDayOfMonth(1), BigDecimal.valueOf(amount), "214 kWh",
                Vietnam.today().plusDays(daysToPay), false));
    }

    @Override
    public Optional<Bill> find(String provider, String customerCode) {
        return Optional.ofNullable(bills.get(customerCode));
    }
}
