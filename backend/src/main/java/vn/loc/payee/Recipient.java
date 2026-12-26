package vn.loc.payee;

import java.time.OffsetDateTime;
import java.util.UUID;

record Recipient(UUID id, String bank, String accountNo, String name, String nickname, boolean favourite, OffsetDateTime createdAt) {
}
