package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.OrderController.Order;

class OrderControllerTest {

    private final CallbackSender callbacks = mock(CallbackSender.class);
    private BankProperties properties;
    private OrderController bank;

    @BeforeEach
    void openBank(@TempDir Path directory) throws Exception {
        properties = new BankProperties(URI.create("http://unused"), URI.create("http://unused"), "secret", Duration.ZERO, Duration.ofMillis(10),
                directory.resolve("orders.jsonl"));
        bank = new OrderController(book(), callbacks, properties);
    }

    @Test
    void repeatedReferencePaysOnce() throws Exception {
        var first = bank.submit(order("LOC1", "123456"));
        var second = bank.submit(order("LOC1", "123456"));

        assertThat(first.status()).isEqualTo("ACCEPTED");
        assertThat(second.providerRef()).isEqualTo(first.providerRef());
        verify(callbacks, times(1)).sendLater(any(), eq(1));
    }

    @Test
    void rejectsRightAway() throws Exception {
        assertThat(bank.submit(order("LOC2", "123401")).status()).isEqualTo("REJECTED");
        verify(callbacks, never()).sendLater(any(), eq(1));
    }

    @Test
    void lostTransferIsUnknownUntilItIsSentAgain() throws Exception {
        assertThatThrownBy(() -> bank.submit(order("LOC3", "123405"))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> bank.get("LOC3")).isInstanceOf(ResponseStatusException.class);

        assertThat(bank.submit(order("LOC3", "123405")).status()).isEqualTo("ACCEPTED");
    }

    @Test
    void paidWithoutCallbackCanStillBeQueried() throws Exception {
        bank.submit(order("LOC4", "123403"));

        assertThat(bank.get("LOC4").status()).isEqualTo("SUCCEEDED");
        verify(callbacks, never()).sendLater(any(), eq(1));
    }

    @Test
    void amountChoosesTheScenarioWithoutAReceiver() throws Exception {
        var declined = bank.submit(new Order("LOC5", null, null, null, null, new BigDecimal("50001"), "VND"));
        var refunded = bank.submit(new Order("RF1", null, null, null, "LOC5", new BigDecimal("50000"), "VND"));

        assertThat(declined.status()).isEqualTo("REJECTED");
        assertThat(declined.failureCode()).isEqualTo("DECLINED");
        assertThat(refunded.status()).isEqualTo("ACCEPTED");
    }

    @Test
    void ordersSurviveARestart() throws Exception {
        var paid = bank.submit(order("LOC6", "123456"));

        var restarted = new OrderController(book(), callbacks, properties);

        assertThat(restarted.get("LOC6").status()).isEqualTo("SUCCEEDED");
        assertThat(restarted.submit(order("LOC6", "123456")).providerRef()).isEqualTo(paid.providerRef());
    }

    @Test
    void statementShowsPaidOrdersAndTheThreeMistakes() throws Exception {
        bank.submit(order("OK", "123456"));
        bank.submit(order("REFUSED", "123401"));
        bank.submit(order("WRONG", "123407"));
        bank.submit(order("MISSING", "123408"));
        bank.submit(order("TWICE", "123409"));
        bank.submit(new Order("PAY", null, null, null, null, new BigDecimal("50000"), "VND"));

        var statement = new StatementController(book()).statement(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));

        assertThat(statement).extracting(l -> l.reference() + " " + l.direction() + " " + l.amount())
                .containsExactly("OK OUT 50000", "WRONG OUT 49000", "TWICE OUT 50000", "TWICE OUT 50000", "PAY IN 50000");
        assertThat(statement).extracting(StatementController.Line::providerRef).doesNotHaveDuplicates();
    }

    private OrderBook book() throws Exception {
        return new OrderBook(properties, JsonMapper.shared());
    }

    private static Order order(String reference, String accountNo) {
        return new Order(reference, "VCB", accountNo, "TRAN VAN B", null, new BigDecimal("50000"), "VND");
    }
}
