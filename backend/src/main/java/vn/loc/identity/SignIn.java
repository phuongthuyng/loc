package vn.loc.identity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * @param newDevice this device had never signed in to the account before
 * @param answer    what the customer said about it, null while nobody asked
 */
record SignIn(UUID id, @JsonIgnore UUID sessionId, String deviceName, @JsonIgnore UUID deviceId, String ipAddress, Outcome outcome,
        boolean newDevice, Answer answer, OffsetDateTime createdAt) {

    enum Outcome {
        OK, WRONG_PIN, REFUSED
    }

    enum Answer {
        MINE, NOT_MINE
    }
}
