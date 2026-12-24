package vn.loc.transaction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/transfers")
class TransferController {

    record TransferRequest(
            @NotNull @Pattern(regexp = "[A-Z]{2,10}") String toBank,
            @NotNull @Pattern(regexp = "\\d{6,19}") String toAccountNo,
            @NotBlank @Size(max = 100) String toName,
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @Size(max = 140) String note,
            @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    private final TransferService transfers;
    private final TransactionStore transactions;
    private final PinVerifier pins;

    TransferController(TransferService transfers, TransactionStore transactions, PinVerifier pins) {
        this.transfers = transfers;
        this.transactions = transactions;
        this.pins = pins;
    }

    @PostMapping
    ResponseEntity<Object> create(
            @AuthenticationPrincipal Jwt user,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        UUID userId = UUID.fromString(user.getSubject());
        pins.verify(userId, request.pin());
        TransferView view = transfers.create(userId, idempotencyKey, new TransferService.Command(
                request.toBank(), request.toAccountNo(), request.toName().strip(), Money.vnd(request.amount()), request.note()));
        return switch (view.status()) {
            case FAILED -> ResponseEntity.unprocessableContent().body(problem(view));
            case SUCCEEDED -> ResponseEntity.status(HttpStatus.CREATED).body(view);
            default -> ResponseEntity.accepted().body(view);
        };
    }

    @GetMapping("/{id}")
    TransferView get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return transactions.ofUser(UUID.fromString(user.getSubject()), id).map(TransferView::of).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "TRANSFER_NOT_FOUND", "No transfer has this id"));
    }

    @GetMapping
    List<TransferView> latest(
            @AuthenticationPrincipal Jwt user, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return transactions.latestOfUser(UUID.fromString(user.getSubject()), limit).stream().map(TransferView::of).toList();
    }

    private static ProblemDetail problem(TransferView view) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_CONTENT, "There is not enough available money");
        problem.setProperty("code", view.failureCode());
        problem.setProperty("transfer", view);
        return problem;
    }
}
