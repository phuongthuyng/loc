package vn.loc.backoffice;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;

/** What employees may see about a customer. The list hides the phone number, and opening one customer is logged. */
@Service
class Customers {

    enum Filter {
        ALL, ACTIVE, LOCKED, UNVERIFIED
    }

    /** @param lastSignInAt null when the customer has not signed in since sign-ins are kept */
    record Line(UUID id, String fullName, String maskedPhone, String kycStatus, String status, OffsetDateTime lastSignInAt,
            OffsetDateTime createdAt) {
    }

    /** @param pinLockedUntil set while too many wrong PINs keep the customer out */
    record Profile(UUID id, String fullName, String phone, String accountNo, String kycStatus, String status,
            OffsetDateTime pinLockedUntil, BigDecimal balance, BigDecimal reserved, String currency, int openDisputes,
            OffsetDateTime createdAt) {
    }

    /** @param reserved held for transfers that have no result yet */
    record Balance(String kind, BigDecimal balance, BigDecimal reserved) {
    }

    /** @param strange signed in on and not yet confirmed by the customer */
    record Devices(int open, int strange) {
    }

    record Shop(UUID id, String name, String role, String status) {
    }

    record Detail(Profile customer, List<Balance> balances, Devices devices, List<Shop> shops) {
    }

    private final JdbcClient jdbc;
    private final AuditLog audit;

    Customers(JdbcClient jdbc, AuditLog audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** @param query a whole phone number, a part of the name or the reference of a transfer, empty for the newest customers */
    List<Line> search(String query, Filter filter, int limit) {
        String name = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return jdbc.sql("""
                SELECT id, full_name, left(phone, 4) || ' *** ' || right(phone, 3) AS masked_phone, kyc_status, status, created_at,
                    (SELECT max(s.created_at) FROM sign_ins s WHERE s.user_id = users.id AND s.outcome = 'OK') AS last_sign_in_at
                FROM users
                WHERE (phone = :query OR full_name ILIKE '%' || :name || '%'
                        OR id IN (SELECT t.user_id FROM transactions t WHERE t.reference = upper(:query)))
                    AND CASE :filter WHEN 'ACTIVE' THEN status = 'ACTIVE' WHEN 'LOCKED' THEN status <> 'ACTIVE'
                        WHEN 'UNVERIFIED' THEN kyc_status <> 'VERIFIED' ELSE true END
                ORDER BY created_at DESC LIMIT :limit""")
                .param("query", query).param("name", name).param("filter", filter.name()).param("limit", limit).query(Line.class).list();
    }

    @Transactional
    public Detail open(Staff staff, UUID id) {
        Profile profile = jdbc.sql("""
                SELECT u.id, u.full_name, u.phone, a.account_no, u.kyc_status, u.status,
                    CASE WHEN c.locked_until > now() THEN c.locked_until END AS pin_locked_until,
                    b.ledger_balance AS balance, b.reserved_balance AS reserved, l.currency,
                    (SELECT count(*) FROM disputes d WHERE d.user_id = u.id AND d.status <> 'CLOSED') AS open_disputes, u.created_at
                FROM users u JOIN bank_accounts a ON a.user_id = u.id JOIN ledger_accounts l ON l.id = a.ledger_account_id
                JOIN account_balances b ON b.account_id = l.id LEFT JOIN user_credentials c ON c.user_id = u.id
                WHERE u.id = :id""").param("id", id).query(Profile.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "customer_not_found", "No customer has this id"));
        audit.byStaff(staff, "CUSTOMER_VIEWED", "CUSTOMER", id, null, null, null);
        List<Balance> balances = jdbc.sql("""
                SELECT 'ACCOUNT' AS kind, :balance AS balance, :reserved AS reserved
                UNION ALL SELECT 'WALLET', coalesce(sum(b.ledger_balance - b.reserved_balance), 0), coalesce(sum(b.reserved_balance), 0)
                    FROM ledger_accounts l JOIN account_balances b ON b.account_id = l.id
                    WHERE l.owner_id = :id AND l.kind = 'CUSTOMER_WALLET'
                UNION ALL SELECT 'JARS', coalesce(sum(balance), 0), 0 FROM jars WHERE user_id = :id AND status = 'OPEN'
                UNION ALL SELECT 'SAVINGS', coalesce(sum(principal), 0), 0 FROM savings_deposits WHERE user_id = :id AND status = 'OPEN'""")
                .param("id", id).param("balance", profile.balance()).param("reserved", profile.reserved()).query(Balance.class).list();
        Devices devices = jdbc.sql("""
                SELECT (SELECT count(*) FROM sessions WHERE user_id = :id AND revoked_at IS NULL AND expires_at > now()) AS open,
                    (SELECT count(*) FROM sign_ins WHERE user_id = :id AND outcome = 'OK' AND new_device AND answer IS NULL) AS strange""")
                .param("id", id).query(Devices.class).single();
        return new Detail(profile, balances, devices, jdbc.sql("""
                SELECT m.id, m.name, mm.role, m.status FROM merchant_members mm JOIN merchants m ON m.id = mm.merchant_id
                WHERE mm.user_id = :id ORDER BY m.name""").param("id", id).query(Shop.class).list());
    }
}
