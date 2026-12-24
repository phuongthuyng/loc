package vn.loc.transaction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import vn.loc.transaction.BankReply.Result;

/** Answers as each test tells it to, by receiving account. */
@TestComponent
@Primary
public class FakeBank implements BankClient {

    private final Map<String, BankReply> submitReplies = new ConcurrentHashMap<>();
    private final Map<String, BankReply> queryReplies = new ConcurrentHashMap<>();
    private final Map<String, String> accountByReference = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> submits = new ConcurrentHashMap<>();

    void onSubmit(String accountNo, Result result) {
        submitReplies.put(accountNo, reply(result));
    }

    void onQuery(String accountNo, Result result) {
        queryReplies.put(accountNo, reply(result));
    }

    int submitsTo(String accountNo) {
        return submits.getOrDefault(accountNo, new AtomicInteger()).get();
    }

    @Override
    public BankReply submit(Transaction t) {
        accountByReference.put(t.reference(), t.toAccountNo());
        submits.computeIfAbsent(t.toAccountNo(), key -> new AtomicInteger()).incrementAndGet();
        return submitReplies.getOrDefault(t.toAccountNo(), BankReply.of(Result.ACCEPTED));
    }

    @Override
    public BankReply query(String reference) {
        return queryReplies.getOrDefault(accountByReference.get(reference), BankReply.of(Result.NO_ANSWER));
    }

    private static BankReply reply(Result result) {
        return new BankReply(result, null, result == Result.REJECTED ? "ACCOUNT_CLOSED" : null);
    }
}
