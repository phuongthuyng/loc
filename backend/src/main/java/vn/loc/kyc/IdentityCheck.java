package vn.loc.kyc;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * What a customer may know about their own check.
 *
 * @param cardNumber shortened
 * @param answerBy when an employee has decided at the latest, only while the check is in review
 */
public record IdentityCheck(UUID id, String reference, Status status, Reason reason, String fullName, LocalDate birthDate,
        String cardNumber, String address, LocalDate cardExpiresOn, String note, OffsetDateTime answerBy, OffsetDateTime createdAt) {

    public enum Status {
        APPROVED, IN_REVIEW,
        /** The photos have to be taken again. */
        RETAKE, REJECTED
    }

    public enum Reason {
        CARD_UNREADABLE, FACE_UNSURE, WATCHLISTED, CARD_IN_USE, CARD_EXPIRING, NAME_DIFFERS, ASKED_AGAIN
    }

    public enum Photo {
        FRONT, BACK, FACE
    }

    /** Photos are Base64, as JPEG or PNG. */
    public record Submission(String card, String front, String back, String face, UUID deviceId) {
    }
}
