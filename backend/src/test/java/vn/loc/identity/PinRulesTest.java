package vn.loc.identity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.loc.shared.ApiException;

class PinRulesTest {

    private static final LocalDate BIRTH_DATE = LocalDate.of(1998, 3, 14);

    @ParameterizedTest
    @ValueSource(strings = {"000000", "777777", "123456", "567890", "654321", "140398", "980314", "031498"})
    void refusesWhatSomebodyWouldTryFirst(String pin) {
        assertThatThrownBy(() -> PinRules.check(pin, BIRTH_DATE)).isInstanceOf(ApiException.class);
    }

    @Test
    void acceptsOthers() {
        assertThatCode(() -> PinRules.check("246810", BIRTH_DATE)).doesNotThrowAnyException();
        assertThatCode(() -> PinRules.check("140398", null)).doesNotThrowAnyException();
    }
}
