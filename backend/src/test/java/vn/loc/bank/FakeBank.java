package vn.loc.bank;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
    private final Map<String, AtomicInteger> submits = new ConcurrentHashMap<>();

    public void onSubmit(Object key, Result result) {
        submitReplies.put(key.toString(), reply(result));
    }

    public void onQuery(Object key, Result result) {
        queryReplies.put(key.toString(), reply(result));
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

    private static String key(BankOrder order) {
        return order.toAccountNo() != null ? order.toAccountNo() : order.money().amount().toPlainString();
    }

    private static BankReply reply(Result result) {
        return new BankReply(result, null, result == Result.REJECTED ? "ACCOUNT_CLOSED" : null);
    }
}
