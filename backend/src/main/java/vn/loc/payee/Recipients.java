package vn.loc.payee;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.Bank;
import vn.loc.corebanking.BankAccounts;
import vn.loc.payee.RecipientStore.Action;
import vn.loc.shared.ApiException;

@Service
class Recipients {

    record Detail(Recipient recipient, List<RecipientStore.Change> changes) {
    }

    private final RecipientStore recipients;
    private final BankAccounts accounts;
    private final Bank bank;

    Recipients(RecipientStore recipients, BankAccounts accounts, Bank bank) {
        this.recipients = recipients;
        this.accounts = accounts;
        this.bank = bank;
    }

    /** Asks the bank that keeps the account, so that the sender sees the real name before paying. */
    String ownerName(String bankCode, String accountNo) {
        return (BankAccounts.LOC.equals(bankCode) ? accounts.byNumber(accountNo).map(BankAccounts.BankAccount::ownerName)
                : bank.ownerName(bankCode, accountNo)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "account_not_found", "No account has this number"));
    }

    @Transactional
    public Recipient add(UUID userId, String name, String bankCode, String accountNo, String nickname, boolean favourite,
            String device) {
        if (BankAccounts.LOC.equals(bankCode) && accounts.ofUser(userId).accountNo().equals(accountNo)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "same_account", "This is the customer's own account");
        }
        var recipient = new Recipient(UUID.randomUUID(), bankCode, accountNo, name, nickname, favourite, null);
        if (!recipients.insert(userId, recipient)) {
            throw new ApiException(HttpStatus.CONFLICT, "recipient_exists", "This account is saved already");
        }
        recipients.addChange(recipient.id(), Action.ADDED, device);
        return get(userId, recipient.id());
    }

    List<Recipient> ofUser(UUID userId) {
        return recipients.ofUser(userId);
    }

    Detail detail(UUID userId, UUID id) {
        return new Detail(get(userId, id), recipients.changes(id));
    }

    @Transactional
    public Recipient change(UUID userId, UUID id, String nickname, boolean favourite, String device) {
        get(userId, id);
        recipients.update(id, nickname, favourite);
        recipients.addChange(id, Action.CHANGED, device);
        return get(userId, id);
    }

    void remove(UUID userId, UUID id) {
        if (!recipients.delete(userId, id)) {
            throw notFound();
        }
    }

    private Recipient get(UUID userId, UUID id) {
        return recipients.find(userId, id).orElseThrow(Recipients::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "recipient_not_saved", "No saved recipient has this id");
    }
}
