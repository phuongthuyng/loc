package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.OrderController.Order;

class BillControllerTest {

    @Test
    void aBillStaysTheSameUntilItIsPaid(@TempDir Path directory) throws Exception {
        var properties = new BankProperties(URI.create("http://unused"), URI.create("http://unused"), "secret", Duration.ZERO, Duration.ofMillis(10),
                directory.resolve("orders.jsonl"));
        var orders = new OrderBook(properties, JsonMapper.builder().build());
        var bills = new BillController(new AccountController(), orders);
        var bill = bills.bill("EVNHCM", "PE01000123456");

        assertThat(bill.paid()).isFalse();
        assertThat(bill.used()).endsWith(" kWh");
        assertThat(bills.bill("EVNHCM", "PE01000123456")).isEqualTo(bill);
        assertThatThrownBy(() -> bills.bill("EVNHCM", "PE01000123400")).hasMessageContaining("404");

        new OrderController(orders, mock(CallbackSender.class), properties)
                .submit(new Order("HD1", "EVNHCM", "PE01000123456", bill.customerName(), null, new BigDecimal("150000"), "VND"));
        assertThat(bills.bill("EVNHCM", "PE01000123456").paid()).isTrue();
        assertThat(bills.bill("FPT", "PE01000123456").paid()).isFalse();
    }
}
