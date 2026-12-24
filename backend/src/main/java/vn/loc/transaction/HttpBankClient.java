package vn.loc.transaction;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.loc.transaction.BankReply.Result;

@Component
class HttpBankClient implements BankClient {

    private static final Logger log = LoggerFactory.getLogger(HttpBankClient.class);

    record SubmitRequest(String reference, String toBank, String toAccountNo, String toName, BigDecimal amount, String currency) {
    }

    record BankTransfer(String providerRef, String status, String failureCode) {
    }

    private final RestClient http;

    HttpBankClient(RestClient.Builder builder, BankProperties properties) {
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requests.setReadTimeout(properties.readTimeout());
        this.http = builder.baseUrl(properties.baseUrl()).requestFactory(requests).build();
    }

    @Override
    public BankReply submit(Transaction t) {
        return call(t.reference(), Result.NO_ANSWER, () -> http.post().uri("/transfers").contentType(MediaType.APPLICATION_JSON)
                .body(new SubmitRequest(t.reference(), t.toBank(), t.toAccountNo(), t.toName(),
                        t.money().amount(), t.money().currency()))
                .retrieve().body(BankTransfer.class));
    }

    @Override
    public BankReply query(String reference) {
        return call(reference, Result.NOT_FOUND,
                () -> http.get().uri("/transfers/{reference}", reference).retrieve().body(BankTransfer.class));
    }

    private BankReply call(String reference, Result on404, Supplier<BankTransfer> request) {
        try {
            BankTransfer answer = request.get();
            return switch (answer == null ? "" : String.valueOf(answer.status())) {
                case "ACCEPTED" -> new BankReply(Result.ACCEPTED, answer.providerRef(), null);
                case "SUCCEEDED" -> new BankReply(Result.SUCCEEDED, answer.providerRef(), null);
                case "REJECTED" -> new BankReply(Result.REJECTED, answer.providerRef(), answer.failureCode());
                default -> BankReply.of(Result.NO_ANSWER);
            };
        } catch (HttpClientErrorException.NotFound e) {
            return BankReply.of(on404);
        } catch (RestClientException e) {
            log.warn("The bank gave no clear answer for {}: {}", reference, e.toString());
            return BankReply.of(Result.NO_ANSWER);
        }
    }
}
