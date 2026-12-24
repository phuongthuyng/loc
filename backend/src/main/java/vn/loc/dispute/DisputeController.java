package vn.loc.dispute;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.dispute.Dispute.Outcome;
import vn.loc.dispute.Dispute.Reason;
import vn.loc.dispute.Dispute.Status;

/** Disputes as the customer sees them. */
@RestController
@RequestMapping("/api/v1/disputes")
class DisputeController {

    record OpenRequest(@NotNull UUID transferId, @NotNull Reason reason, @NotBlank @Size(max = 1000) String text) {
    }

    record Reply(@NotBlank @Size(max = 1000) String text) {
    }

    /** Who works on it stays inside Lộc. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID id, UUID transferId, Reason reason, Status status, Outcome outcome, OffsetDateTime dueAt,
            OffsetDateTime createdAt, List<Dispute.Message> messages) {

        static View of(Dispute d, List<Dispute.Message> messages) {
            return new View(d.id(), d.transactionId(), d.reason(), d.status(), d.outcome(), d.dueAt(), d.createdAt(), messages);
        }

        static View of(Disputes.Detail detail) {
            return of(detail.dispute(), detail.messages());
        }
    }

    private final Disputes disputes;

    DisputeController(Disputes disputes) {
        this.disputes = disputes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    View open(@AuthenticationPrincipal Jwt user, @Valid @RequestBody OpenRequest request) {
        return View.of(disputes.open(id(user), request.transferId(), request.reason(), request.text()));
    }

    @GetMapping
    List<View> all(@AuthenticationPrincipal Jwt user) {
        return disputes.ofUser(id(user)).stream().map(d -> View.of(d, null)).toList();
    }

    @GetMapping("/{id}")
    View get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return View.of(disputes.detailOfUser(id(user), id));
    }

    @PostMapping("/{id}/messages")
    View reply(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody Reply reply) {
        return View.of(disputes.reply(id(user), id, reply.text()));
    }

    @PostMapping("/{id}/acceptance")
    View accept(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return View.of(disputes.accept(id(user), id));
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
