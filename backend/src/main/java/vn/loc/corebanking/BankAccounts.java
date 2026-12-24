package vn.loc.corebanking;

import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.identity.UserRegistered;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@Service
public class BankAccounts {

    /** Lộc's own code in the {@code toBank} field. */
    public static final String LOC = "LOC";

    public record BankAccount(UUID id, UUID userId, String accountNo, String ownerName) {
    }

    private static final String SELECT = """
            SELECT a.ledger_account_id, a.user_id, a.account_no, u.full_name
            FROM bank_accounts a JOIN users u ON u.id = a.user_id""";

    private final JdbcClient jdbc;
    private final Ledger ledger;

    BankAccounts(JdbcClient jdbc, Ledger ledger) {
        this.jdbc = jdbc;
        this.ledger = ledger;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    void openFor(UserRegistered user) {
        UUID ledgerAccount = ledger.openAccount(Ledger.OwnerType.CUSTOMER, user.userId(), AccountKind.CUSTOMER_MAIN, Money.VND);
        jdbc.sql("INSERT INTO bank_accounts (ledger_account_id, user_id, account_no) VALUES (:id, :user, :no)")
                .param("id", ledgerAccount).param("user", user.userId()).param("no", user.phone()).update();
    }

    public BankAccount ofUser(UUID userId) {
        return find(" WHERE a.user_id = :value", userId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "account_not_found", "This customer has no account"));
    }

    public Optional<BankAccount> byNumber(String accountNo) {
        return find(" WHERE a.account_no = :value", accountNo);
    }

    private Optional<BankAccount> find(String where, Object value) {
        return jdbc.sql(SELECT + where).param("value", value)
                .query((rs, n) -> new BankAccount(rs.getObject("ledger_account_id", UUID.class),
                        rs.getObject("user_id", UUID.class), rs.getString("account_no"), rs.getString("full_name")))
                .optional();
    }
}
