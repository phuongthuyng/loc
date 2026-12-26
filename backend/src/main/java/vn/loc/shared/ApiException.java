package vn.loc.shared;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** A failure the caller can act on. {@code code} is stable, the message is only for developers. */
public class ApiException extends RuntimeException {

    public static final String AMOUNT_INVALID = "amount_invalid";
    static final String INVALID_REQUEST = "invalid_request";

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> details;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    /** @param details facts the caller needs, for example how long to wait */
    public ApiException(HttpStatus status, String code, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    Map<String, Object> details() {
        return details;
    }

    public static ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setProperty("code", code);
        problem.setProperty("correlationId", Correlation.current());
        return problem;
    }
}
