package vn.loc.wallet;

import java.time.OffsetDateTime;
import java.util.UUID;

record LinkedBank(UUID id, UUID userId, String bank, String accountNo, Status status, String providerRef, int tries,
        OffsetDateTime createdAt) {

    enum Status {
        PENDING, ACTIVE, REMOVED
    }
}
