package vn.loc.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.kyc.IdentityCheck;

@RestController
@RequestMapping("/api/v1/profile")
class ProfileController {

    record Contact(@Email @Size(max = 100) String email, @Size(max = 200) String address) {
    }

    private final Profiles profiles;

    ProfileController(Profiles profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    Profiles.Profile get(@AuthenticationPrincipal Jwt user) {
        return profiles.of(id(user));
    }

    @PutMapping
    Profiles.Profile change(@AuthenticationPrincipal Jwt user, @Valid @RequestBody Contact contact) {
        return profiles.change(id(user), blankToNull(contact.email()), blankToNull(contact.address()));
    }

    @PostMapping("/identity-checks")
    @ResponseStatus(HttpStatus.CREATED)
    IdentityCheck check(@AuthenticationPrincipal Jwt user, @Valid @RequestBody IdentityPhotos photos) {
        return profiles.check(id(user), photos.submission());
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
