package vn.loc.shared;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ProblemDetail handle(ApiException e) {
        ProblemDetail problem = ApiException.problem(e.status(), e.code(), e.getMessage());
        e.details().forEach(problem::setProperty);
        return problem;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return invalid(e.getBindingResult().getFieldErrors().stream());
    }

    /** Spring reports the body this way when the same method also has rules for its headers or parameters. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Stream<FieldError> ofBody = e.getBeanResults().stream().flatMap(result -> result.getFieldErrors().stream());
        Stream<FieldError> ofParameters = e.getValueResults().stream().flatMap(result -> {
            String name = String.valueOf(result.getMethodParameter().getParameterName());
            return result.getResolvableErrors().stream()
                    .map(error -> new FieldError(name, name, String.valueOf(error.getDefaultMessage())));
        });
        return invalid(Stream.concat(ofBody, ofParameters));
    }

    private static ResponseEntity<Object> invalid(Stream<FieldError> errors) {
        Map<String, String> fields = errors
                .collect(Collectors.toMap(FieldError::getField, f -> String.valueOf(f.getDefaultMessage()), (a, b) -> a));
        ProblemDetail problem = fields.keySet().equals(Set.of("amount"))
                ? ApiException.problem(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID, "The amount is not valid")
                : ApiException.problem(HttpStatus.BAD_REQUEST, ApiException.INVALID_REQUEST, "Some fields are not valid");
        problem.setProperty("fields", fields);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            problem.setProperty("code", ApiException.INVALID_REQUEST);
            problem.setProperty("correlationId", Correlation.current());
        }
        return response;
    }
}
