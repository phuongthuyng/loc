package vn.loc.staff;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TotpTest {

    /** "12345678901234567890" from the examples of the standard, in base 32. */
    private static final String RFC_6238 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @ParameterizedTest
    @CsvSource({"59, 287082", "1111111109, 081804", "1111111111, 050471", "1234567890, 005924", "2000000000, 279037"})
    void codesMatchTheStandard(long time, String code) {
        assertThat(Totp.code(RFC_6238, Totp.step(Instant.ofEpochSecond(time)))).isEqualTo(code);
    }

    @Test
    void codeIsAcceptedOnceAndOnlyNearItsTime() {
        Instant now = Instant.ofEpochSecond(1111111111);
        long step = Totp.step(now);
        String code = Totp.code(RFC_6238, step);

        assertThat(Totp.accept(RFC_6238, code, now, 0)).hasValue(step);
        assertThat(Totp.accept(RFC_6238, code, now, step)).isEmpty();
        assertThat(Totp.accept(RFC_6238, code, now.plusSeconds(30), 0)).hasValue(step);
        assertThat(Totp.accept(RFC_6238, code, now.plusSeconds(90), 0)).isEmpty();
    }
}
