package vn.loc.staff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff")
class StaffAuthController {

    record SignIn(@NotNull @Size(max = 255) String email, @NotNull @Size(max = 128) String password,
            @NotNull @Pattern(regexp = "\\d{6}") String code) {
    }

    /** @param permissions what the role allows right now, so that a page can hide the rest */
    record Me(UUID id, String email, String fullName, StaffRole role, List<Permission> permissions) {
    }

    private final StaffSessions sessions;
    private final StaffProperties properties;

    StaffAuthController(StaffSessions sessions, StaffProperties properties) {
        this.sessions = sessions;
        this.properties = properties;
    }

    @PostMapping("/auth/sign-in")
    StaffSessions.Token signIn(@Valid @RequestBody SignIn request) {
        return sessions.signIn(request.email(), request.password(), request.code());
    }

    /** For the portal: the token goes into a cookie that no script can read. */
    @PostMapping("/auth/browser-sign-in")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signInBrowser(@Valid @RequestBody SignIn request, HttpServletResponse response) {
        setCookie(response, sessions.signIn(request.email(), request.password(), request.code()).accessToken(), properties.sessionTtl());
    }

    @PostMapping("/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOut(HttpServletRequest request, HttpServletResponse response) {
        StaffSecurity.token(request).ifPresent(sessions::signOut);
        setCookie(response, "", Duration.ZERO);
    }

    @GetMapping("/me")
    Me me(@AuthenticationPrincipal Staff staff) {
        return new Me(staff.id(), staff.email(), staff.fullName(), staff.role(), staff.role().permissions());
    }

    private void setCookie(HttpServletResponse response, String token, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(StaffSecurity.COOKIE, token).httpOnly(true)
                .secure(properties.secureCookie()).sameSite("Strict").path("/api/v1/staff").maxAge(maxAge).build().toString());
    }
}
