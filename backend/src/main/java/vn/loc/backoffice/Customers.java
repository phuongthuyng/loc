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

    record Line(UUID id, String fullName, String maskedPhone, String status, OffsetDateTime createdAt) {
    }

    /** @param pinLockedUntil set while too many wrong PINs keep the customer out */
    record Profile(UUID id, String fullName, String phone, String accountNo, String kycStatus, String status,
            OffsetDateTime pinLockedUntil, BigDecimal balance, BigDecimal reserved, String currency, int openDisputes,
            OffsetDateTime createdAt) {
    }

    record Shop(UUID id, String name, String role, String status) {
    }

    record Detail(Profile customer, List<Shop> shops) {
    }

    private final JdbcClient jdbc;
    private final AuditLog audit;

    Customers(JdbcClient jdbc, AuditLog audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** @param query a whole phone number or a part of the name, empty for the newest customers */
    List<Line> search(String query, int limit) {
        String name = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return jdbc.sql("""
                SELECT id, full_name, left(phone, 3) || '•••' || right(phone, 3) AS masked_phone, status, created_at FROM users
                WHERE phone = :query OR full_name ILIKE '%' || :name || '%' ORDER BY created_at DESC LIMIT :limit""")
                .param("query", query).param("name", name).param("limit", limit).query(Line.class).list();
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
        return new Detail(profile, jdbc.sql("""
                SELECT m.id, m.name, mm.role, m.status FROM merchant_members mm JOIN merchants m ON m.id = mm.merchant_id
                WHERE mm.user_id = :id ORDER BY m.name""").param("id", id).query(Shop.class).list());
    }
}
