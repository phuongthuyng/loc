package vn.loc.staff;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/** @param details what exactly was asked for, so that a yes covers these values and no others */
public record Approval(UUID id, String action, String targetType, UUID targetId, Map<String, String> details, String reason,
        Status status, UUID requestedBy, String requestedByName, UUID decidedBy, String decidedByName, String decisionNote,
        OffsetDateTime createdAt, OffsetDateTime decidedAt) {

    public enum Status {
        PENDING, APPROVED, REJECTED, WITHDRAWN
    }
}
