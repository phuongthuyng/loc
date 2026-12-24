package vn.loc.staff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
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

    private final StaffSessions sessions;

    StaffAuthController(StaffSessions sessions) {
        this.sessions = sessions;
    }

    @PostMapping("/auth/sign-in")
    StaffSessions.Token signIn(@Valid @RequestBody SignIn request) {
        return sessions.signIn(request.email(), request.password(), request.code());
    }

    @PostMapping("/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOut(HttpServletRequest request) {
        StaffSecurity.token(request).ifPresent(sessions::signOut);
    }

    @GetMapping("/me")
    Staff me(@AuthenticationPrincipal Staff staff) {
        return staff;
    }
}
