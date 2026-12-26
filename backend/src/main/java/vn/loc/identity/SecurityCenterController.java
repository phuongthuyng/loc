package vn.loc.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/security")
class SecurityCenterController {

    record PinChange(@NotNull @Pattern(regexp = "\\d{6}") String pin, @NotNull @Pattern(regexp = "\\d{6}") String newPin) {
    }

    private final SecurityCenter security;
    private final SignIns signIns;
    private final WebSignIns webSignIns;

    SecurityCenterController(SecurityCenter security, SignIns signIns, WebSignIns webSignIns) {
        this.security = security;
        this.signIns = signIns;
        this.webSignIns = webSignIns;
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

    @GetMapping("/sign-ins")
    List<SignIn> signIns(@AuthenticationPrincipal Jwt user, @RequestParam(defaultValue = "30") @Min(1) @Max(100) int limit) {
        return signIns.latest(id(user), limit);
    }

    @GetMapping("/sign-ins/{id}")
    SignIn signIn(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return signIns.get(id(user), id);
    }

    @PostMapping("/sign-ins/{id}/confirmation")
    SignIn mine(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return signIns.mine(id(user), id);
    }

    @PostMapping("/sign-ins/{id}/lock")
    SignIn notMine(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return signIns.notMine(id(user), session(user), id);
    }

    @GetMapping("/web-sign-ins")
    List<WebSignIns.View> webSignIns(@AuthenticationPrincipal Jwt user) {
        return webSignIns.waiting(id(user));
    }

    @GetMapping("/web-sign-ins/{id}")
    WebSignIns.View webSignIn(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return webSignIns.get(id(user), id);
    }

    @PostMapping("/web-sign-ins/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void letIn(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        webSignIns.answer(id(user), id, true);
    }

    @PostMapping("/web-sign-ins/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void keepOut(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        webSignIns.answer(id(user), id, false);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }

    private static UUID session(Jwt user) {
        return UUID.fromString(user.getClaimAsString("sid"));
    }
}
