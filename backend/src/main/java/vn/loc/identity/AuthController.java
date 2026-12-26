package vn.loc.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    static final String PHONE = "0[35789]\\d{8}";
    static final String PIN = "\\d{6}";

    /** The name comes from the card. Without an identity check the customer says it, and can show the card later. */
    record RegisterRequest(
            @NotBlank String phoneProof,
            @Size(max = 100) String fullName,
            UUID identityCheckId,
            @NotNull @Pattern(regexp = PIN) String pin,
            @Size(max = 60) String device,
            UUID deviceId) {

        @AssertTrue
        boolean isNamed() {
            return identityCheckId != null || fullName != null && !fullName.isBlank();
        }
    }

    record LoginRequest(
            @NotNull @Pattern(regexp = PHONE) String phone,
            @NotNull @Pattern(regexp = PIN) String pin,
            @Size(max = 60) String device,
            UUID deviceId) {
    }

    record RefreshRequest(@NotBlank String refreshToken) {
    }

    record WebSignInRequest(@Pattern(regexp = PHONE) String phone, @Size(max = 60) String browser) {
    }

    record SecretRequest(@NotBlank String secret) {
    }

    private final AuthService auth;
    private final WebSignIns webSignIns;

    AuthController(AuthService auth, WebSignIns webSignIns) {
        this.auth = auth;
        this.webSignIns = webSignIns;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthService.Tokens register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return auth.register(request.phoneProof(), request.fullName(), request.identityCheckId(), request.pin(),
                new Device(request.deviceId(), request.device()), http.getRemoteAddr());
    }

    @PostMapping("/login")
    AuthService.Tokens login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return auth.login(request.phone(), request.pin(), new Device(request.deviceId(), request.device()),
                http.getRemoteAddr());
    }

    @PostMapping("/web-sign-ins")
    @ResponseStatus(HttpStatus.CREATED)
    WebSignIns.Started askTheApp(@Valid @RequestBody WebSignInRequest request, HttpServletRequest http) {
        return webSignIns.start(request.phone(), request.browser(), http.getRemoteAddr());
    }

    /** 202 without a body while the customer has not answered in the app. */
    @PostMapping("/web-sign-ins/{id}/tokens")
    ResponseEntity<AuthService.Tokens> finish(@PathVariable UUID id, @Valid @RequestBody SecretRequest request) {
        return webSignIns.finish(id, request.secret()).map(ResponseEntity::ok).orElse(ResponseEntity.accepted().build());
    }

    @PostMapping("/refresh")
    AuthService.Tokens refresh(@Valid @RequestBody RefreshRequest request) {
        return auth.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }
}
