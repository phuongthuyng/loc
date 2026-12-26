package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IdentityControllerTest {

    private final IdentityController identity = new IdentityController();

    @Test
    void lastDigitsOfTheCardChooseTheAnswer() {
        assertThat(check("079198000214")).isEqualTo(new IdentityController.Result(true, 97, false));
        assertThat(check("079198000282").faceScore()).isEqualTo(82);
        assertThat(check("079198000200").readable()).isFalse();
        assertThat(check("079198000213").watchlisted()).isTrue();
    }

    private IdentityController.Result check(String number) {
        return identity.check(new IdentityController.CheckRequest(number, "", "", ""));
    }
}
