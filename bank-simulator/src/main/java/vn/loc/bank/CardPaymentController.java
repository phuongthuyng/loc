package vn.loc.bank;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.bank.CardNetwork.Answer;
import vn.loc.bank.CardNetwork.Message;

/** The shop's card terminal. The last two digits of the amount choose what the shop does after it was approved. */
@RestController
@RequestMapping("/card-payments")
class CardPaymentController {

    private static final BigDecimal HUNDRED = new BigDecimal(100);
    private static final int SHOP_GIVES_UP = 2;
    private static final int SHOP_FORGETS = 3;

    record Purchase(String cardNumber, String expiry, String securityCode, String cardPin, String channel, String merchantName,
            String categoryCode, BigDecimal amount) {
    }

    record RefundRequest(BigDecimal amount) {
    }

    record Result(String networkRef, boolean approved, String reason) {
    }

    private final CardNetwork network;

    CardPaymentController(CardNetwork network) {
        this.network = network;
    }

    @PostMapping
    Result pay(@RequestBody Purchase purchase) {
        String networkRef = newReference("CRD");
        Answer answer = network.send(new Message("AUTHORIZE", networkRef, null, purchase.cardNumber(), purchase.expiry(),
                purchase.securityCode(), purchase.cardPin(), purchase.channel(), purchase.merchantName(), purchase.categoryCode(),
                purchase.amount(), "VND"));
        if (answer.approved()) {
            switch (purchase.amount().remainder(HUNDRED).intValue()) {
                case SHOP_GIVES_UP -> network.sendLater(Message.later("RELEASE", networkRef, null, null));
                case SHOP_FORGETS -> { }
                default -> network.sendLater(Message.later("CAPTURE", networkRef, null, purchase.amount()));
            }
        }
        return new Result(networkRef, answer.approved(), answer.reason());
    }

    @PostMapping("/{networkRef}/refunds")
    Result refund(@PathVariable String networkRef, @RequestBody RefundRequest request) {
        Answer answer = network.send(Message.later("REFUND", networkRef, newReference("CRF"), request.amount()));
        return new Result(networkRef, answer.approved(), answer.reason());
    }

    private static String newReference(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
