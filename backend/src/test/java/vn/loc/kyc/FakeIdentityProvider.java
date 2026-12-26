package vn.loc.kyc;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** The last two digits of the card number choose the answer. A new photo called "stranger" shows somebody else. */
@TestComponent
@Primary
public class FakeIdentityProvider implements IdentityProvider {

    @Override
    public Result check(String cardNumber, String front, String back, String face) {
        return new Result(!cardNumber.endsWith("00"), cardNumber.endsWith("82") ? 82 : 97, cardNumber.endsWith("13"));
    }

    @Override
    public int compare(String cardNumber, String knownFace, String face) {
        return face.equals("stranger") ? 20 : 97;
    }
}
