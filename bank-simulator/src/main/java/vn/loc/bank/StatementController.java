package vn.loc.bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.bank.OrderController.Processed;

/** The daily statement. Three scenarios make it disagree with what the bank answered before. */
@RestController
class StatementController {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MISTAKE = new BigDecimal(1000);

    record Line(String providerRef, String reference, String direction, BigDecimal amount, String currency,
            OffsetDateTime bookedAt) {
    }

    private final OrderBook orders;

    StatementController(OrderBook orders) {
        this.orders = orders;
    }

    @GetMapping("/statements/{date}")
    List<Line> statement(@PathVariable LocalDate date) {
        return orders.paidOn(date, VIETNAM).stream().flatMap(StatementController::lines).toList();
    }

    private static Stream<Line> lines(Processed processed) {
        BigDecimal amount = processed.order().amount();
        return switch (processed.order().scenario()) {
            case MISSING_ON_STATEMENT -> Stream.empty();
            case WRONG_ON_STATEMENT -> Stream.of(line(processed, "", amount.subtract(MISTAKE)));
            case TWICE_ON_STATEMENT -> Stream.of(line(processed, "", amount), line(processed, "-2", amount));
            default -> Stream.of(line(processed, "", amount));
        };
    }

    private static Line line(Processed processed, String suffix, BigDecimal amount) {
        var order = processed.order();
        boolean collected = order.toAccountNo() == null && order.originalReference() == null;
        return new Line(processed.providerRef() + suffix, order.reference(), collected ? "IN" : "OUT", amount, order.currency(),
                processed.at());
    }
}
