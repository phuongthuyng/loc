package vn.loc.identity;

import jakarta.validation.Valid;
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
import vn.loc.identity.PhoneCodes.Purpose;
import vn.loc.kyc.IdentityCheck;
import vn.loc.kyc.IdentityChecks;

/** What somebody can do before signing in: prove a phone number, show the card and the face, and replace a forgotten PIN. */
@RestController
@RequestMapping("/api/v1/auth")
class OnboardingController {

    record CodeRequest(@NotNull @Pattern(regexp = AuthController.PHONE) String phone, @NotNull Purpose purpose) {
    }

    record TypedCode(@NotNull @Pattern(regexp = "\\d{6}") String code) {
    }

    record ProofRequest(@NotBlank String phoneProof) {
    }

    record CheckRequest(@NotBlank String phoneProof, @NotNull @Valid IdentityPhotos photos) {
    }

    record FaceRequest(@NotBlank String phoneProof, @NotBlank @Size(max = IdentityPhotos.MAX) String face) {
    }

    record NewPin(@NotBlank String phoneProof, @NotNull @Pattern(regexp = AuthController.PIN) String newPin) {
    }

    private final PhoneCodes codes;
    private final IdentityChecks identity;
    private final PinResets resets;

    OnboardingController(PhoneCodes codes, IdentityChecks identity, PinResets resets) {
        this.codes = codes;
        this.identity = identity;
        this.resets = resets;
    }

    @PostMapping("/codes")
    @ResponseStatus(HttpStatus.CREATED)
    PhoneCodes.Sent sendCode(@Valid @RequestBody CodeRequest request) {
        return codes.send(request.phone(), request.purpose());
    }

    @PostMapping("/codes/{id}/verification")
    PhoneCodes.Proof verifyCode(@PathVariable UUID id, @Valid @RequestBody TypedCode typed) {
        return codes.verify(id, typed.code());
    }

    @PostMapping("/identity-checks")
    @ResponseStatus(HttpStatus.CREATED)
    IdentityCheck check(@Valid @RequestBody CheckRequest request) {
        return identity.submit(codes.owner(request.phoneProof(), Purpose.REGISTER).phone(), null, null, request.photos().submission());
    }

    /** Lets somebody go on who left the app while an employee was looking at the photos. 204 when there was no check. */
    @PostMapping("/identity-checks/latest")
    ResponseEntity<IdentityCheck> latestCheck(@Valid @RequestBody ProofRequest request) {
        return identity.latestWithoutAccount(codes.owner(request.phoneProof(), Purpose.REGISTER).phone())
                .map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/pin-resets/face")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void compareFace(@Valid @RequestBody FaceRequest request) {
        resets.compareFace(request.phoneProof(), request.face());
    }

    @PostMapping("/pin-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPin(@Valid @RequestBody NewPin request) {
        resets.reset(request.phoneProof(), request.newPin());
    }
}
