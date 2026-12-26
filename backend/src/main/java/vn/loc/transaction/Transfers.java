package vn.loc.transaction;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.Money;

/** Lets other modules send money for a customer. They check the PIN before. */
@Service
public class Transfers {

    public record Order(String toBank, String toAccountNo, String toName, Money money, String note) {
    }

    private final TransferService transfers;

    Transfers(TransferService transfers) {
        this.transfers = transfers;
    }

    /** Returns the id of the transfer, which can have failed already for lack of money. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID send(UUID userId, String idempotencyKey, Order order) {
        return transfers.create(userId, idempotencyKey, new TransferService.Command(
                order.toBank(), order.toAccountNo(), order.toName(), order.money(), order.note())).id();
    }
}
