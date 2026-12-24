package vn.loc.card;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.BankSignature;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

/** Messages of the card network. It waits for the answer while the customer stands at the counter. */
@RestController
class CardNetworkController {

    enum Type {
        AUTHORIZE, CAPTURE, RELEASE, REFUND
    }

    /** @param refundRef only for a refund, unique for each one */
    record Message(@NotNull Type type, @NotBlank @Size(max = 64) String networkRef, @Size(min = 1, max = 64) String refundRef,
            String cardNumber, String expiry, String securityCode, String cardPin, Channel channel,
            @Size(max = 100) String merchantName, @Pattern(regexp = "\\d{4}") String categoryCode,
            @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount, String currency) {

        boolean isComplete() {
            return switch (type) {
                case AUTHORIZE -> Stream.of(cardNumber, expiry, channel, merchantName, categoryCode, amount, currency)
                        .noneMatch(Objects::isNull);
                case CAPTURE -> amount != null && currency != null;
                case RELEASE -> true;
                case REFUND -> refundRef != null && amount != null && currency != null;
            };
        }

        Money money() {
            return new Money(amount, currency);
        }
    }

    private static final CardPayments.Decision DONE = new CardPayments.Decision(true, null);

    private final CardPayments payments;
    private final BankSignature signatures;
    private final JsonMapper json;
    private final Validator validator;

    CardNetworkController(CardPayments payments, BankSignature signatures, JsonMapper json, Validator validator) {
        this.payments = payments;
        this.signatures = signatures;
        this.json = json;
        this.validator = validator;
    }

    @PostMapping("/api/v1/callbacks/cards")
    CardPayments.Decision receive(@RequestHeader("X-Timestamp") long timestamp, @RequestHeader("X-Signature") String signature,
            @RequestBody String body) {
        signatures.verify(timestamp, signature, body);
        Message message = parse(body);
        switch (message.type()) {
            case AUTHORIZE -> {
                return payments.authorize(new CardPayments.Request(message.networkRef(), message.cardNumber(), message.expiry(),
                        message.securityCode(), message.cardPin(), message.channel(), message.merchantName().strip(),
                        message.categoryCode(), message.money()));
            }
            case CAPTURE -> payments.capture(message.networkRef(), message.money());
            case RELEASE -> payments.release(message.networkRef());
            case REFUND -> payments.refund(message.networkRef(), message.refundRef(), message.money());
        }
        return DONE;
    }

    /** The body is read by hand, because the signature covers its exact text. */
    private Message parse(String body) {
        try {
            Message message = json.readValue(body, Message.class);
            if (validator.validate(message).isEmpty() && message.isComplete()) {
                return message;
            }
        } catch (JacksonException e) {
            // Not logged: the text may hold a card number.
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_message", "The message is not complete");
    }
}
