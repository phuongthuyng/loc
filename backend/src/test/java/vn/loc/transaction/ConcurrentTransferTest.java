package vn.loc.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;

class ConcurrentTransferTest extends TransferTest {

    @Autowired
    private LedgerCheck check;
    @Autowired
    private TransferService transfers;

    @Test
    void hundredTransfersAtOnceNeverOverspend() throws Exception {
        var sender = customerWith(1_000_000);
        var receiver = customerWith(0);

        List<TransferView> results = atOnce(IntStream.range(0, 100).<Callable<TransferView>>mapToObj(i ->
                () -> transfers.create(sender.account().userId(), newKey(), toLoc(receiver, 70_000))).toList());

        assertThat(results).filteredOn(r -> r.status() == TransactionStatus.SUCCEEDED).hasSize(14);
        assertThat(results).filteredOn(r -> r.status() == TransactionStatus.FAILED).hasSize(86);
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(20_000));
        assertThat(balance(sender).reserved()).isEqualTo(Money.vnd(0));
        assertThat(balance(receiver).ledger()).isEqualTo(Money.vnd(980_000));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void sameKeySentTwentyTimesAtOnceMakesOneTransfer() throws Exception {
        var sender = customerWith(1_000_000);
        var receiver = customerWith(0);
        String key = newKey();

        List<TransferView> results = atOnce(IntStream.range(0, 20).<Callable<TransferView>>mapToObj(i ->
                () -> transfers.create(sender.account().userId(), key, toLoc(receiver, 100_000))).toList());

        assertThat(results).extracting(TransferView::id).containsOnly(results.getFirst().id());
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(900_000));
        assertThat(balance(receiver).ledger()).isEqualTo(Money.vnd(100_000));
    }

    @Test
    void twoPeoplePayingEachOtherDoNotBlock() throws Exception {
        var one = customerWith(1_000_000);
        var two = customerWith(1_000_000);

        List<Callable<TransferView>> work = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            work.add(() -> transfers.create(one.account().userId(), newKey(), toLoc(two, 10_000)));
            work.add(() -> transfers.create(two.account().userId(), newKey(), toLoc(one, 10_000)));
        }

        assertThat(atOnce(work)).extracting(TransferView::status).containsOnly(TransactionStatus.SUCCEEDED);
        assertThat(balance(one).ledger()).isEqualTo(Money.vnd(1_000_000));
        assertThat(balance(two).ledger()).isEqualTo(Money.vnd(1_000_000));
    }

    private static TransferService.Command toLoc(Customer receiver, long amount) {
        return new TransferService.Command(
                BankAccounts.LOC, receiver.account().accountNo(), "NGUYEN MINH ANH", Money.vnd(amount), null);
    }

    private static <T> List<T> atOnce(List<Callable<T>> work) throws Exception {
        List<T> results = new ArrayList<>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<T> result : executor.invokeAll(work)) {
                results.add(result.get());
            }
        }
        return results;
    }
}
