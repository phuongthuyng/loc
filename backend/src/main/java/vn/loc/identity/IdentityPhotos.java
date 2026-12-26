package vn.loc.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import vn.loc.kyc.IdentityCheck.Submission;

/** @param card the text of the QR code on the front of the card */
record IdentityPhotos(@NotBlank @Size(max = 500) String card, @NotBlank @Size(max = MAX) String front, @NotBlank @Size(max = MAX) String back,
        @NotBlank @Size(max = MAX) String face, UUID deviceId) {

    /** About 1.5 MB of picture. */
    static final int MAX = 2_000_000;

    Submission submission() {
        return new Submission(card, front, back, face, deviceId);
    }
}
