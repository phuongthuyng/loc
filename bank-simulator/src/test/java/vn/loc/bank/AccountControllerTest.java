package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AccountControllerTest {

    private final AccountController accounts = new AccountController();

    @Test
    void sameNumberAlwaysHasTheSameOwner() {
        assertThat(accounts.owner("BIDV", "12410006735")).isEqualTo(accounts.owner("BIDV", "12410006735"));
        assertThat(accounts.owner("BIDV", "12410006735").name()).matches("[A-Z]+ [A-Z]+ [A-Z]+");
    }

    @Test
    void someNumbersHaveNoOwner() {
        assertThatThrownBy(() -> accounts.owner("BIDV", "12410000")).isInstanceOf(ResponseStatusException.class);
    }
}
