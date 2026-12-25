package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.shared.Names;
import vn.loc.staff.AuditLog;

@Service
class Merchants {

    enum Status {
        PENDING_REVIEW, CHANGES_REQUESTED, REJECTED, ACTIVE, SUSPENDED
    }

    record Merchant(UUID id, String name, String website, Status status, BigDecimal feeRate, int paymentMinutes,
            UUID walletAccountId, OffsetDateTime createdAt, String taxCode, String representative, String reviewNote,
            String payoutBank, String payoutAccountNo, String payoutAccountName) {
    }

    record Application(String name, String website, String taxCode, String representative) {
    }

    record Member(UUID id, String name, String phone, MerchantRole role, OffsetDateTime joinedAt) {
    }

    private record MemberRow(UUID id, UUID userId, MerchantRole role, OffsetDateTime createdAt) {
    }

    record PayoutAccount(String bank, String accountNo, String name) {
    }

    private final JdbcClient jdbc;
    private final Ledger ledger;
    private final BankAccounts accounts;
    private final GatewayProperties properties;
    private final AuditLog audit;

    Merchants(JdbcClient jdbc, Ledger ledger, BankAccounts accounts, GatewayProperties properties, AuditLog audit) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.accounts = accounts;
        this.properties = properties;
        this.audit = audit;
    }

    /** The shop cannot take payments until its application is approved. */
    @Transactional
    public Merchant apply(UUID ownerId, Application application) {
        UUID id = UUID.randomUUID();
        UUID wallet = ledger.openAccount(Ledger.OwnerType.MERCHANT, id, AccountKind.MERCHANT_WALLET, Money.VND);
        jdbc.sql("""
                INSERT INTO merchants (id, name, website, tax_code, representative, status, fee_rate, payment_minutes, wallet_account_id)
                VALUES (:id, :name, :website, :tax, :representative, 'PENDING_REVIEW', :fee, :minutes, :wallet)""")
                .param("id", id).param("name", application.name()).param("website", application.website())
                .param("tax", application.taxCode()).param("representative", application.representative())
                .param("fee", properties.feeRate())
                .param("minutes", properties.paymentTtl().toMinutes()).param("wallet", wallet).update();
        addMember(id, ownerId, MerchantRole.OWNER);
        return get(id);
    }

    @Transactional
    public void invite(UUID merchantId, UUID ownerId, String phone, MerchantRole role) {
        if (role == MerchantRole.OWNER) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "role_invalid", "A shop has one owner");
        }
        UUID userId = accounts.byNumber(phone).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "user_not_found", "This phone number has no account"))
                .userId();
        if (!addMember(merchantId, userId, role)) {
            throw new ApiException(HttpStatus.CONFLICT, "already_member", "This person already works for the shop");
        }
        audit.byCustomer(ownerId, "MEMBER_ADDED", "MERCHANT", merchantId, null, Map.of("userId", userId, "role", role));
    }

    List<Member> members(UUID merchantId) {
        return jdbc.sql("SELECT id, user_id, role, created_at FROM merchant_members WHERE merchant_id = :merchant ORDER BY created_at")
                .param("merchant", merchantId).query(MemberRow.class).list().stream().map(row -> {
                    BankAccounts.BankAccount account = accounts.ofUser(row.userId());
                    return new Member(row.id(), account.ownerName(), account.accountNo(), row.role(), row.createdAt());
                }).toList();
    }

    @Transactional
    public void removeMember(UUID merchantId, UUID ownerId, UUID memberId) {
        MemberRow member = jdbc.sql("""
                SELECT id, user_id, role, created_at FROM merchant_members WHERE merchant_id = :merchant AND id = :id FOR UPDATE""")
                .param("merchant", merchantId).param("id", memberId).query(MemberRow.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "member_not_found", "Nobody in this shop has this id"));
        if (member.role() == MerchantRole.OWNER) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "role_invalid", "The owner cannot leave the shop");
        }
        jdbc.sql("DELETE FROM merchant_members WHERE id = :id").param("id", memberId).update();
        audit.byCustomer(ownerId, "MEMBER_REMOVED", "MERCHANT", merchantId,
                Map.of("userId", member.userId(), "role", member.role()), null);
    }

    Optional<MerchantRole> roleOf(UUID merchantId, UUID userId) {
        return jdbc.sql("SELECT role FROM merchant_members WHERE merchant_id = :merchant AND user_id = :user")
                .param("merchant", merchantId).param("user", userId).query(MerchantRole.class).optional();
    }

    /** Corrects an application that has not been approved yet and puts it back in the queue. */
    @Transactional
    public Merchant correct(UUID merchantId, Application application) {
        Merchant before = getForUpdate(merchantId);
        if (before.status() != Status.PENDING_REVIEW && before.status() != Status.CHANGES_REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "application_closed", "This application has already been decided");
        }
        jdbc.sql("""
                UPDATE merchants SET name = :name, website = :website, tax_code = :tax, representative = :representative,
                    status = 'PENDING_REVIEW'
                WHERE id = :id""")
                .param("name", application.name()).param("website", application.website()).param("tax", application.taxCode())
                .param("representative", application.representative()).param("id", merchantId).update();
        return get(merchantId);
    }

    /** Money can only go to an account of the person who represents the shop. */
    @Transactional
    public Merchant changePayoutAccount(UUID merchantId, UUID ownerId, PayoutAccount account) {
        Merchant before = getForUpdate(merchantId);
        if (BankAccounts.LOC.equals(account.bank())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "payout_bank_invalid", "Use an account at another bank");
        }
        if (before.representative() != null && !Names.same(before.representative(), account.name())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "payout_name_mismatch",
                    "The account must belong to the representative of the shop");
        }
        jdbc.sql("""
                UPDATE merchants SET payout_bank = :bank, payout_account_no = :no, payout_account_name = :name WHERE id = :id""")
                .param("bank", account.bank()).param("no", account.accountNo()).param("name", account.name())
                .param("id", merchantId).update();
        audit.byCustomer(ownerId, "PAYOUT_ACCOUNT_CHANGED", "MERCHANT", merchantId, payoutAccount(before), account);
        return get(merchantId);
    }

    static PayoutAccount payoutAccount(Merchant merchant) {
        return merchant.payoutBank() == null ? null
                : new PayoutAccount(merchant.payoutBank(), merchant.payoutAccountNo(), merchant.payoutAccountName());
    }

    void setStatus(UUID merchantId, Status status, String note) {
        jdbc.sql("UPDATE merchants SET status = :status, review_note = :note WHERE id = :id")
                .param("status", status.name()).param("note", note).param("id", merchantId).update();
    }

    /** @param status null for all shops */
    List<Merchant> withStatus(Status status, int limit) {
        return jdbc.sql("SELECT * FROM merchants WHERE :status::text IS NULL OR status = :status ORDER BY created_at LIMIT :limit")
                .param("status", status == null ? null : status.name()).param("limit", limit).query(Merchant.class).list();
    }

    Map<UUID, String> names(List<UUID> ids) {
        return jdbc.sql("SELECT id, name FROM merchants WHERE id = ANY(:ids)").param("ids", ids.toArray(UUID[]::new))
                .query((rs, n) -> Map.entry(rs.getObject("id", UUID.class), rs.getString("name"))).stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    Optional<Merchant> find(UUID id) {
        return jdbc.sql("SELECT * FROM merchants WHERE id = :id").param("id", id).query(Merchant.class).optional();
    }

    Merchant getForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM merchants WHERE id = :id FOR UPDATE").param("id", id).query(Merchant.class).single();
    }

    Merchant get(UUID id) {
        return find(id).orElseThrow();
    }

    Merchant requireActive(UUID id) {
        Merchant merchant = get(id);
        if (merchant.status() != Status.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "merchant_not_active", "This shop cannot take payments now");
        }
        return merchant;
    }

    List<Merchant> ofUser(UUID userId) {
        return jdbc.sql("""
                SELECT m.* FROM merchants m JOIN merchant_members mm ON mm.merchant_id = m.id
                WHERE mm.user_id = :user ORDER BY m.created_at""")
                .param("user", userId).query(Merchant.class).list();
    }

    private boolean addMember(UUID merchantId, UUID userId, MerchantRole role) {
        return jdbc.sql("""
                INSERT INTO merchant_members (id, merchant_id, user_id, role) VALUES (:id, :merchant, :user, :role)
                ON CONFLICT (merchant_id, user_id) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("merchant", merchantId).param("user", userId)
                .param("role", role.name()).update() == 1;
    }
}
