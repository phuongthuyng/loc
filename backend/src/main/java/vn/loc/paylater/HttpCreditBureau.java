package vn.loc.paylater;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.loc.shared.ApiException;

@Component
class HttpCreditBureau implements CreditBureau {

    record Person(String cardNumber) {
    }

    record CreditRecord(boolean overdue) {
    }

    private final RestClient http;

    HttpCreditBureau(RestClient.Builder builder, PayLaterProperties properties) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.http = builder.baseUrl(properties.creditBureauUrl()).requestFactory(requests).build();
    }

    @Override
    public boolean isClean(String cardNumber) {
        try {
            // The card number stays out of the address, which servers write to their logs.
            return !http.post().uri("/credit-records/search").contentType(MediaType.APPLICATION_JSON).body(new Person(cardNumber))
                    .retrieve().requiredBody(CreditRecord.class).overdue();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "bureau_unavailable", "The credit history cannot be read right now");
        }
    }

    @Override
    public void reportOverdue(String cardNumber) {
        http.post().uri("/credit-records/overdue").contentType(MediaType.APPLICATION_JSON).body(new Person(cardNumber))
                .retrieve().toBodilessEntity();
    }
}
