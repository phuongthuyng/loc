package vn.loc.bank;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import vn.loc.bank.BankReply.Result;

/** Answers as each test tells it to: by receiving account for transfers, by amount for collections and refunds. */
@TestComponent
@Primary
public class FakeBank implements BankClient {

    private final Map<String, BankReply> submitReplies = new ConcurrentHashMap<>();
    private final Map<String, BankReply> queryReplies = new ConcurrentHashMap<>();
    private final List<StatementLine> statement = new CopyOnWriteArrayList<>();
    private final Map<String, AtomicInteger> submits = new ConcurrentHashMap<>();

    public void onSubmit(Object key, Result result) {
        submitReplies.put(key.toString(), reply(result));
    }

    public void onQuery(Object key, Result result) {
        queryReplies.put(key.toString(), reply(result));
    }

    /** What the statement of every day says. Lines that were already read are skipped by the caller. */
    public void putOnStatement(StatementLine line) {
        statement.add(line);
    }

    public int submitsTo(Object key) {
        return submits.getOrDefault(key.toString(), new AtomicInteger()).get();
    }

    @Override
    public BankReply submit(BankOrder order) {
        submits.computeIfAbsent(key(order), key -> new AtomicInteger()).incrementAndGet();
        return submitReplies.getOrDefault(key(order), BankReply.of(Result.ACCEPTED));
    }

    @Override
    public BankReply query(BankOrder order) {
        return queryReplies.getOrDefault(key(order), BankReply.of(Result.NO_ANSWER));
    }

    /** Accounts that end in 00 do not exist. */
    @Override
    public Optional<String> ownerName(String bank, String accountNo) {
        return accountNo.endsWith("00") ? Optional.empty() : Optional.of("VU NGOC MAI");
    }

    /** Accounts that end in 99 belong to somebody else. */
    @Override
    public BankLinks.Answer startLink(String bank, String accountNo, String ownerName) {
        return accountNo.endsWith("00") ? BankLinks.Refused.NO_ACCOUNT
                : accountNo.endsWith("99") ? BankLinks.Refused.OTHER_OWNER : new BankLinks.Started("LNK" + accountNo);
    }

    @Override
    public boolean confirmLink(String reference, String code) {
        return linkCode(reference).equals(code);
    }

    @Override
    public String linkCode(String reference) {
        return "135790";
    }

    @Override
    public List<StatementLine> statement(LocalDate date) {
        return List.copyOf(statement);
    }

    private static String key(BankOrder order) {
        return order.toAccountNo() != null ? order.toAccountNo() : order.money().amount().toPlainString();
    }

    private static BankReply reply(Result result) {
        return new BankReply(result, null, result == Result.REJECTED ? "ACCOUNT_CLOSED" : null);
    }
}
