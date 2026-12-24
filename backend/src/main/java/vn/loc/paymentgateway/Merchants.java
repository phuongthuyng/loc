package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@Service
class Merchants {

    enum Status {
        PENDING_REVIEW, ACTIVE, SUSPENDED
    }

    record Merchant(UUID id, String name, String website, Status status, BigDecimal feeRate, int paymentMinutes,
            UUID walletAccountId, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;
    private final Ledger ledger;
    private final BankAccounts accounts;
    private final GatewayProperties properties;

    Merchants(JdbcClient jdbc, Ledger ledger, BankAccounts accounts, GatewayProperties properties) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.accounts = accounts;
        this.properties = properties;
    }

    /** The shop cannot take payments until its application is approved. */
    @Transactional
    public Merchant apply(UUID ownerId, String name, String website) {
        UUID id = UUID.randomUUID();
        UUID wallet = ledger.openAccount(Ledger.OwnerType.MERCHANT, id, AccountKind.MERCHANT_WALLET, Money.VND);
        jdbc.sql("""
                INSERT INTO merchants (id, name, website, status, fee_rate, payment_minutes, wallet_account_id)
                VALUES (:id, :name, :website, 'PENDING_REVIEW', :fee, :minutes, :wallet)""")
                .param("id", id).param("name", name).param("website", website).param("fee", properties.feeRate())
                .param("minutes", properties.paymentTtl().toMinutes()).param("wallet", wallet).update();
        addMember(id, ownerId, MerchantRole.OWNER);
        return get(id);
    }

    @Transactional
    public void invite(UUID merchantId, String phone, MerchantRole role) {
        if (role == MerchantRole.OWNER) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "role_invalid", "A shop has one owner");
        }
        UUID userId = accounts.byNumber(phone).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "user_not_found", "This phone number has no account"))
                .userId();
        if (!addMember(merchantId, userId, role)) {
            throw new ApiException(HttpStatus.CONFLICT, "already_member", "This person already works for the shop");
        }
    }

    void approve(UUID merchantId) {
        jdbc.sql("UPDATE merchants SET status = 'ACTIVE' WHERE id = :id AND status = 'PENDING_REVIEW'")
                .param("id", merchantId).update();
    }

    Merchant get(UUID id) {
        return jdbc.sql("SELECT * FROM merchants WHERE id = :id").param("id", id).query(Merchant.class).single();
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
