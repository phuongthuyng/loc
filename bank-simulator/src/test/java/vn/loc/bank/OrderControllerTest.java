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
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import vn.loc.bank.OrderController.Order;

class OrderControllerTest {

    private final CallbackSender callbacks = mock(CallbackSender.class);
    private final OrderController bank = new OrderController(callbacks,
            new BankProperties(URI.create("http://unused"), "secret", Duration.ZERO, Duration.ofMillis(10)));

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

    private static Order order(String reference, String accountNo) {
        return new Order(reference, "VCB", accountNo, "TRAN VAN B", null, new BigDecimal("50000"), "VND");
    }
}
