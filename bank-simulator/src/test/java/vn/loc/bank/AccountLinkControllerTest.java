package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import vn.loc.bank.AccountLinkController.Code;
import vn.loc.bank.AccountLinkController.LinkRequest;

class AccountLinkControllerTest {

    private final AccountLinkController links = new AccountLinkController();

    @Test
    void onlyTheRightCodeConfirms() {
        String reference = links.start(new LinkRequest("VCB", "0011223344", "NGUYEN THI MAY")).reference();
        String code = links.code(reference).code();

        assertThatThrownBy(() -> links.confirm(reference, new Code(code + "0"))).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("422");
        links.confirm(reference, new Code(code));
        assertThat(code).matches("\\d{6}");
    }

    @Test
    void refusesUnknownAccountsAndOtherOwners() {
        assertThatThrownBy(() -> links.start(new LinkRequest("VCB", "0011223300", "A"))).hasMessageContaining("404");
        assertThatThrownBy(() -> links.start(new LinkRequest("VCB", "0011223399", "A"))).hasMessageContaining("409");
    }
}
