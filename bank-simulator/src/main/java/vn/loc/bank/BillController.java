package vn.loc.bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Stands in for the companies that send bills: one bill per customer and month. Codes that end in 00 are unknown. */
@RestController
class BillController {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int DAYS_TO_PAY = 5;

    record Bill(String customerName, LocalDate month, BigDecimal amount, String used, LocalDate dueOn, boolean paid) {
    }

    private final AccountController people;
    private final OrderBook orders;

    BillController(AccountController people, OrderBook orders) {
        this.people = people;
        this.orders = orders;
    }

    @GetMapping("/bills/{provider}/{customerCode}")
    Bill bill(@PathVariable String provider, @PathVariable String customerCode) {
        if (customerCode.endsWith("00")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        LocalDate today = LocalDate.now(VIETNAM);
        LocalDate month = today.withDayOfMonth(1);
        int size = 60 + Math.floorMod((provider + customerCode + month).hashCode(), 260);
        return new Bill(people.owner(provider, customerCode).name(), month, BigDecimal.valueOf(size * 2_500L), used(provider, size),
                today.plusDays(DAYS_TO_PAY), orders.hasPaid(provider, customerCode, month, VIETNAM));
    }

    private static String used(String provider, int size) {
        if (provider.startsWith("EVN")) {
            return size + " kWh";
        }
        return provider.equals("SAWACO") || provider.equals("HAWACOM") ? size / 10 + " m³" : null;
    }
}
