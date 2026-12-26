package vn.loc.bank;

import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import vn.loc.shared.ApiException;

/** Connects an account at another bank. That bank checks who owns it and sends a code to the owner. */
@Service
public class BankLinks {

    public sealed interface Answer permits Started, Refused {
    }

    public record Started(String reference) implements Answer {
    }

    public enum Refused implements Answer {
        NO_ACCOUNT, OTHER_OWNER
    }

    private final BankClient client;

    BankLinks(BankClient client) {
        this.client = client;
    }

    public Answer start(String bank, String accountNo, String ownerName) {
        return call(() -> client.startLink(bank, accountNo, ownerName));
    }

    /** False for a wrong code. */
    public boolean confirm(String reference, String code) {
        return call(() -> client.confirmLink(reference, code));
    }

    /** The message on the customer's phone, which only a simulated bank tells. */
    public String demoCode(String reference) {
        return call(() -> client.linkCode(reference));
    }

    private static <T> T call(Supplier<T> question) {
        try {
            return question.get();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "bank_unavailable", "The bank does not answer, try again later");
        }
    }
}
