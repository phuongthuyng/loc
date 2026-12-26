package vn.loc.kyc;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.loc.shared.ApiException;

@Component
class HttpIdentityProvider implements IdentityProvider {

    record CheckRequest(String cardNumber, String front, String back, String face) {
    }

    record CompareRequest(String cardNumber, String knownFace, String face) {
    }

    record Comparison(int faceScore) {
    }

    private final RestClient http;

    HttpIdentityProvider(RestClient.Builder builder, @Value("${loc.identity-provider.base-url}") String baseUrl) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(15));
        this.http = builder.baseUrl(baseUrl).requestFactory(requests).build();
    }

    @Override
    public Result check(String cardNumber, String front, String back, String face) {
        return call(() -> http.post().uri("/identity-checks").contentType(MediaType.APPLICATION_JSON)
                .body(new CheckRequest(cardNumber, front, back, face)).retrieve().requiredBody(Result.class));
    }

    @Override
    public int compare(String cardNumber, String knownFace, String face) {
        return call(() -> http.post().uri("/face-comparisons").contentType(MediaType.APPLICATION_JSON)
                .body(new CompareRequest(cardNumber, knownFace, face)).retrieve().requiredBody(Comparison.class)).faceScore();
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "identity_unavailable", "The photos cannot be checked right now");
        }
    }
}
