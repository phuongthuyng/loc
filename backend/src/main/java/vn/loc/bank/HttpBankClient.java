package vn.loc.bank;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.loc.bank.BankReply.Result;

@Component
class HttpBankClient implements BankClient {

    private static final Logger log = LoggerFactory.getLogger(HttpBankClient.class);

    record SubmitRequest(String reference, String toBank, String toAccountNo, String toName, String originalReference,
            BigDecimal amount, String currency) {
    }

    record Answer(String providerRef, String status, String failureCode) {
    }

    record Owner(String name) {
    }

    record LinkRequest(String bank, String accountNo, String ownerName) {
    }

    record Link(String reference) {
    }

    record LinkCode(String code) {
    }

    private final RestClient http;

    HttpBankClient(RestClient.Builder builder, BankProperties properties) {
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requests.setReadTimeout(properties.readTimeout());
        this.http = builder.baseUrl(properties.baseUrl()).requestFactory(requests).build();
    }

    @Override
    public BankReply submit(BankOrder order) {
        return call(order.reference(), Result.NO_ANSWER, () -> http.post().uri(order.kind().path).contentType(MediaType.APPLICATION_JSON)
                .body(new SubmitRequest(order.reference(), order.toBank(), order.toAccountNo(), order.toName(),
                        order.originalReference(), order.money().amount(), order.money().currency()))
                .retrieve().body(Answer.class));
    }

    @Override
    public BankReply query(BankOrder order) {
        return call(order.reference(), Result.NOT_FOUND,
                () -> http.get().uri(order.kind().path + "/{reference}", order.reference()).retrieve().body(Answer.class));
    }

    @Override
    public List<StatementLine> statement(LocalDate date) {
        return List.of(http.get().uri("/statements/{date}", date).retrieve().requiredBody(StatementLine[].class));
    }

    @Override
    public Optional<String> ownerName(String bank, String accountNo) {
        try {
            return Optional.of(http.get().uri("/accounts/{bank}/{accountNo}", bank, accountNo).retrieve()
                    .requiredBody(Owner.class).name());
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    @Override
    public BankLinks.Answer startLink(String bank, String accountNo, String ownerName) {
        try {
            return new BankLinks.Started(http.post().uri("/account-links").contentType(MediaType.APPLICATION_JSON)
                    .body(new LinkRequest(bank, accountNo, ownerName)).retrieve().requiredBody(Link.class).reference());
        } catch (HttpClientErrorException.NotFound e) {
            return BankLinks.Refused.NO_ACCOUNT;
        } catch (HttpClientErrorException.Conflict e) {
            return BankLinks.Refused.OTHER_OWNER;
        }
    }

    @Override
    public boolean confirmLink(String reference, String code) {
        try {
            http.post().uri("/account-links/{reference}/confirmation", reference).contentType(MediaType.APPLICATION_JSON)
                    .body(new LinkCode(code)).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.UnprocessableContent e) {
            return false;
        }
    }

    @Override
    public String linkCode(String reference) {
        return http.get().uri("/account-links/{reference}/code", reference).retrieve().requiredBody(LinkCode.class).code();
    }

    private BankReply call(String reference, Result on404, Supplier<Answer> request) {
        try {
            Answer answer = request.get();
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
