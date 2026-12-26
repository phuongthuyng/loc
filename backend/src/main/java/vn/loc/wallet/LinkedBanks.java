package vn.loc.wallet;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.bank.BankLinks;
import vn.loc.corebanking.BankAccounts;
import vn.loc.shared.ApiException;
import vn.loc.wallet.LinkedBank.Status;

/**
 * Links the customer's own account at another bank. That bank checks the name and sends the code to the phone it knows, so
 * Lộc never learns the code before the customer types it.
 */
@Service
class LinkedBanks {

    private static final int MAX_BANKS = 5;
    private static final int MAX_TRIES = 3;
    private static final Duration TTL = Duration.ofMinutes(5);

    private final JdbcClient jdbc;
    private final BankLinks links;
    private final BankAccounts accounts;

    LinkedBanks(JdbcClient jdbc, BankLinks links, BankAccounts accounts) {
        this.jdbc = jdbc;
        this.links = links;
        this.accounts = accounts;
    }

    LinkedBank start(UUID userId, String bank, String accountNo) {
        List<LinkedBank> linked = active(userId);
        if (linked.stream().anyMatch(l -> l.bank().equals(bank) && l.accountNo().equals(accountNo))) {
            throw new ApiException(HttpStatus.CONFLICT, "bank_already_linked", "This account is already linked");
        }
        if (linked.size() >= MAX_BANKS) {
            throw new ApiException(HttpStatus.CONFLICT, "too_many_banks", "At most " + MAX_BANKS + " accounts can be linked");
        }
        String ref = switch (links.start(bank, accountNo, accounts.ofUser(userId).ownerName())) {
            case BankLinks.Started started -> started.reference();
            case BankLinks.Refused refused -> throw refused == BankLinks.Refused.NO_ACCOUNT
                    ? new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "account_not_found", "The bank has no such account")
                    : new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "bank_name_mismatch", "The account belongs to someone else");
        };
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO linked_banks (id, user_id, bank, account_no, status, provider_ref)
                VALUES (:id, :user, :bank, :no, 'PENDING', :ref)""")
                .param("id", id).param("user", userId).param("bank", bank).param("no", accountNo).param("ref", ref).update();
        return own(userId, id);
    }

    LinkedBank confirm(UUID userId, UUID id, String code) {
        LinkedBank link = pending(userId, id);
        // Counted before the bank is asked, so tries at the same moment cannot get past the limit.
        int counted = jdbc.sql("UPDATE linked_banks SET tries = tries + 1 WHERE id = :id AND status = 'PENDING' AND tries < :max")
                .param("id", id).param("max", MAX_TRIES).update();
        if (counted == 0) {
            throw expired();
        }
        if (!links.confirm(link.providerRef(), code)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "code_wrong", "The code is wrong");
        }
        try {
            jdbc.sql("UPDATE linked_banks SET status = 'ACTIVE' WHERE id = :id AND status = 'PENDING'").param("id", id).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "bank_already_linked", "This account is already linked");
        }
        return own(userId, id);
    }

    void remove(UUID userId, UUID id) {
        requireActive(userId, id);
        jdbc.sql("UPDATE linked_banks SET status = 'REMOVED' WHERE id = :id").param("id", id).update();
    }

    List<LinkedBank> active(UUID userId) {
        return jdbc.sql("SELECT * FROM linked_banks WHERE user_id = :user AND status = 'ACTIVE' ORDER BY created_at")
                .param("user", userId).query(LinkedBank.class).list();
    }

    LinkedBank requireActive(UUID userId, UUID id) {
        LinkedBank bank = own(userId, id);
        if (bank.status() != Status.ACTIVE) {
            throw notFound();
        }
        return bank;
    }

    LinkedBank pending(UUID userId, UUID id) {
        LinkedBank link = own(userId, id);
        if (link.status() != Status.PENDING || link.createdAt().plus(TTL).isBefore(OffsetDateTime.now())) {
            throw expired();
        }
        return link;
    }

    LinkedBank get(UUID id) {
        return jdbc.sql("SELECT * FROM linked_banks WHERE id = :id").param("id", id).query(LinkedBank.class).single();
    }

    private LinkedBank own(UUID userId, UUID id) {
        return jdbc.sql("SELECT * FROM linked_banks WHERE id = :id AND user_id = :user").param("id", id).param("user", userId)
                .query(LinkedBank.class).optional().orElseThrow(LinkedBanks::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "bank_not_linked", "No linked account has this id");
    }

    private static ApiException expired() {
        return new ApiException(HttpStatus.CONFLICT, "code_expired", "Ask the bank for a new code");
    }
}
