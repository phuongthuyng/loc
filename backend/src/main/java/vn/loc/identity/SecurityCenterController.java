package vn.loc.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/security")
class SecurityCenterController {

    record PinChange(@NotNull @Pattern(regexp = "\\d{6}") String pin, @NotNull @Pattern(regexp = "\\d{6}") String newPin) {
    }

    private final SecurityCenter security;

    SecurityCenterController(SecurityCenter security) {
        this.security = security;
    }

    @GetMapping("/sessions")
    List<SecurityCenter.SessionView> sessions(@AuthenticationPrincipal Jwt user) {
        return security.sessions(id(user), session(user));
    }

    /** Ends all sessions but the one that asks. */
    @DeleteMapping("/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endOthers(@AuthenticationPrincipal Jwt user) {
        security.endOthers(id(user), session(user));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(@AuthenticationPrincipal Jwt user, @PathVariable UUID sessionId) {
        security.end(id(user), sessionId);
    }

    @PutMapping("/pin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePin(@AuthenticationPrincipal Jwt user, @Valid @RequestBody PinChange request) {
        security.changePin(id(user), session(user), request.pin(), request.newPin());
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }

    private static UUID session(Jwt user) {
        return UUID.fromString(user.getClaimAsString("sid"));
    }
}
