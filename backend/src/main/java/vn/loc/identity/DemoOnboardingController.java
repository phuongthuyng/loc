package vn.loc.identity;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PhoneCodes.Purpose;
import vn.loc.kyc.IdentityCheck;
import vn.loc.kyc.IdentityChecks;

/** Stands in for the carrier and for the employee who looks at the photos. */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoOnboardingController {

    record Code(String code) {
    }

    private final PhoneCodes codes;
    private final IdentityChecks identity;

    DemoOnboardingController(PhoneCodes codes, IdentityChecks identity) {
        this.codes = codes;
        this.identity = identity;
    }

    @GetMapping("/api/v1/auth/demo-codes/{id}")
    Code code(@PathVariable UUID id) {
        return new Code(codes.read(id));
    }

    @PostMapping("/api/v1/auth/identity-checks/demo-approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@Valid @RequestBody OnboardingController.ProofRequest request) {
        identity.latestWithoutAccount(codes.owner(request.phoneProof(), Purpose.REGISTER).phone()).map(IdentityCheck::id)
                .ifPresent(identity::approveDemo);
    }

    @PostMapping("/api/v1/demo/identity-checks/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approveOwn(@AuthenticationPrincipal Jwt user) {
        identity.latestOf(UUID.fromString(user.getSubject())).map(IdentityCheck::id).ifPresent(identity::approveDemo);
    }
}
