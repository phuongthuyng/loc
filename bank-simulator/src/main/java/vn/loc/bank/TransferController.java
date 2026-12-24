package vn.loc.bank;

import java.math.BigDecimal;
import java.util.Map;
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
@RequestMapping("/transfers")
class TransferController {

    static final String ACCEPTED = "ACCEPTED";
    static final String SUCCEEDED = "SUCCEEDED";
    static final String REJECTED = "REJECTED";

    record Order(String reference, String toBank, String toAccountNo, String toName, BigDecimal amount, String currency) {
    }

    record Transfer(String providerRef, String status, String failureCode, Order order) {

        Transfer with(String newStatus, String newFailureCode) {
            return new Transfer(providerRef, newStatus, newFailureCode, order);
        }
    }

    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();
    private final Set<String> lostOnce = ConcurrentHashMap.newKeySet();
    private final CallbackSender callbacks;
    private final BankProperties properties;

    TransferController(CallbackSender callbacks, BankProperties properties) {
        this.callbacks = callbacks;
        this.properties = properties;
    }

    /** A repeated reference returns the first transfer and never pays twice. */
    @PostMapping
    Transfer submit(@RequestBody Order order) throws InterruptedException {
        Transfer known = transfers.get(order.reference());
        if (known != null) {
            return known;
        }
        Scenario scenario = Scenario.of(order.toAccountNo());
        if (scenario == Scenario.LOST_ONCE && lostOnce.add(order.reference())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        Transfer created = new Transfer("BNK" + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                ACCEPTED, null, order);
        Transfer earlier = transfers.putIfAbsent(order.reference(), created);
        return earlier != null ? earlier : process(created, scenario);
    }

    @GetMapping("/{reference}")
    Transfer get(@PathVariable String reference) {
        Transfer transfer = transfers.get(reference);
        if (transfer == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return transfer;
    }

    private Transfer process(Transfer transfer, Scenario scenario) throws InterruptedException {
        switch (scenario) {
            case SUCCESS, LOST_ONCE -> callbacks.sendLater(finish(transfer, SUCCEEDED, null), 1);
            case DUPLICATE_CALLBACK -> callbacks.sendLater(finish(transfer, SUCCEEDED, null), 2);
            case REJECT_LATER -> callbacks.sendLater(finish(transfer, REJECTED, "ACCOUNT_CLOSED"), 1);
            case NO_CALLBACK -> finish(transfer, SUCCEEDED, null);
            case HANG -> {
                finish(transfer, SUCCEEDED, null);
                Thread.sleep(properties.hangTime());
            }
            case REJECT_NOW -> {
                return finish(transfer, REJECTED, "ACCOUNT_NOT_FOUND");
            }
        }
        return transfer;
    }

    private Transfer finish(Transfer transfer, String status, String failureCode) {
        Transfer finished = transfer.with(status, failureCode);
        transfers.put(transfer.order().reference(), finished);
        return finished;
    }
}
