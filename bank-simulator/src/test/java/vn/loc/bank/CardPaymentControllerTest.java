package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import vn.loc.bank.CardNetwork.Answer;

class CardPaymentControllerTest {

    private final CardNetwork network = mock(CardNetwork.class);
    private final CardPaymentController terminal = new CardPaymentController(network);

    @Test
    void approvedPaymentIsTakenLater() {
        when(network.send(any())).thenReturn(new Answer(true, null));

        var result = pay("50000");

        assertThat(result.approved()).isTrue();
        verify(network).sendLater(argThat(m -> m.type().equals("CAPTURE") && m.networkRef().equals(result.networkRef())));
    }

    @Test
    void shopCanGiveUpOrForget() {
        when(network.send(any())).thenReturn(new Answer(true, null));

        pay("50003");
        verify(network, never()).sendLater(any());
        pay("50002");
        verify(network).sendLater(argThat(m -> m.type().equals("RELEASE")));
    }

    @Test
    void nothingIsTakenAfterARefusal() {
        when(network.send(any())).thenReturn(new Answer(false, "INSUFFICIENT_FUNDS"));

        assertThat(pay("50000").reason()).isEqualTo("INSUFFICIENT_FUNDS");
        verify(network, never()).sendLater(any());
    }

    private CardPaymentController.Result pay(String amount) {
        return terminal.pay(new CardPaymentController.Purchase("0000123456784826", "09/30", "318", null, "ONLINE", "WinMart",
                "5411", new BigDecimal(amount)));
    }
}
