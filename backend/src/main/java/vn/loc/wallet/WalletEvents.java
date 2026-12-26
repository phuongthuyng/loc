package vn.loc.wallet;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;

@Component
class WalletEvents {

    static final String TOP_UP_REQUESTED = "wallet-top-up.requested";
    static final String WITHDRAWAL_REQUESTED = "wallet-withdrawal.requested";
    static final String TOP_UP_SUCCEEDED = "wallet-top-up.succeeded";
    static final String TOP_UP_FAILED = "wallet-top-up.failed";
    static final String WITHDRAWAL_SUCCEEDED = "wallet-withdrawal.succeeded";
    static final String WITHDRAWAL_FAILED = "wallet-withdrawal.failed";
    static final String SENT = "wallet.sent";

    private record Payload(UUID id) {
    }

    private final Outbox outbox;

    WalletEvents(Outbox outbox) {
        this.outbox = outbox;
    }

    void publish(String type, UUID id) {
        outbox.append(Topics.WALLETS, type, id, new Payload(id));
    }
}
