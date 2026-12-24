package vn.loc.bank;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping({"/transfers", "/collections", "/refunds"})
class OrderController {

    static final String ACCEPTED = "ACCEPTED";
    static final String SUCCEEDED = "SUCCEEDED";
    static final String REJECTED = "REJECTED";

    /** Collections and refunds have no receiving account, so their amount chooses the scenario. */
    record Order(String reference, String toBank, String toAccountNo, String toName, String originalReference,
            BigDecimal amount, String currency) {

        Scenario scenario() {
            return Scenario.of(toAccountNo != null ? toAccountNo : amount.toBigInteger().toString());
        }
    }

    record Processed(String providerRef, String status, String failureCode, OffsetDateTime at, Order order) {

        Processed with(String newStatus, String newFailureCode) {
            return new Processed(providerRef, newStatus, newFailureCode, OffsetDateTime.now(), order);
        }
    }

    private final Set<String> lostOnce = ConcurrentHashMap.newKeySet();
    private final OrderBook orders;
    private final CallbackSender callbacks;
    private final BankProperties properties;

    OrderController(OrderBook orders, CallbackSender callbacks, BankProperties properties) {
        this.orders = orders;
        this.callbacks = callbacks;
        this.properties = properties;
    }

    /** A repeated reference returns the first answer and never moves money twice. */
    @PostMapping
    Processed submit(@RequestBody Order order) throws InterruptedException {
        Processed known = orders.get(order.reference());
        if (known != null) {
            return known;
        }
        Scenario scenario = order.scenario();
        if (scenario == Scenario.LOST_ONCE && lostOnce.add(order.reference())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        Processed created = new Processed("BNK" + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                ACCEPTED, null, OffsetDateTime.now(), order);
        Processed earlier = orders.addIfNew(created);
        return earlier != null ? earlier : process(created, scenario);
    }

    @GetMapping("/{reference}")
    Processed get(@PathVariable String reference) {
        Processed processed = orders.get(reference);
        if (processed == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return processed;
    }

    private Processed process(Processed processed, Scenario scenario) throws InterruptedException {
        switch (scenario) {
            case SUCCESS, LOST_ONCE, WRONG_ON_STATEMENT, MISSING_ON_STATEMENT, TWICE_ON_STATEMENT -> callbacks.sendLater(finish(processed, SUCCEEDED, null), 1);
            case DUPLICATE_CALLBACK -> callbacks.sendLater(finish(processed, SUCCEEDED, null), 2);
            case REJECT_LATER -> callbacks.sendLater(finish(processed, REJECTED, failure(processed, "ACCOUNT_CLOSED")), 1);
            case NO_CALLBACK -> finish(processed, SUCCEEDED, null);
            case HANG -> {
                finish(processed, SUCCEEDED, null);
                Thread.sleep(properties.hangTime());
            }
            case REJECT_NOW -> {
                return finish(processed, REJECTED, failure(processed, "ACCOUNT_NOT_FOUND"));
            }
        }
        return processed;
    }

    private Processed finish(Processed processed, String status, String failureCode) {
        Processed finished = processed.with(status, failureCode);
        orders.save(finished);
        return finished;
    }

    private static String failure(Processed processed, String transferCode) {
        return processed.order().toAccountNo() != null ? transferCode : "DECLINED";
    }
}
