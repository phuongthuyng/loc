package vn.loc.billing;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.loc.shared.ApiException;

@Component
class HttpBillSource implements BillSource {

    private final RestClient http;

    HttpBillSource(RestClient.Builder builder, @Value("${loc.billing.base-url}") String baseUrl) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.http = builder.baseUrl(baseUrl).requestFactory(requests).build();
    }

    @Override
    public Optional<Bill> find(String provider, String customerCode) {
        try {
            return Optional.of(http.get().uri("/bills/{provider}/{code}", provider, customerCode).retrieve().requiredBody(Bill.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "provider_unavailable", "The company does not answer, try again later");
        }
    }
}
