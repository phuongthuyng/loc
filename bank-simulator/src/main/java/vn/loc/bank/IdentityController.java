package vn.loc.bank;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for the company that compares faces. It does not look at the photos: the last two digits of the card number
 * choose the answer.
 */
@RestController
class IdentityController {

    private static final int SURE = 97;

    record CheckRequest(String cardNumber, String front, String back, String face) {
    }

    record CompareRequest(String cardNumber, String knownFace, String face) {
    }

    record Result(boolean readable, int faceScore, boolean watchlisted) {
    }

    record Comparison(int faceScore) {
    }

    @PostMapping("/identity-checks")
    Result check(@RequestBody CheckRequest request) {
        String number = request.cardNumber();
        return new Result(!number.endsWith("00"), number.endsWith("82") || number.endsWith("84") ? Integer.parseInt(number.substring(10)) : SURE,
                number.endsWith("13"));
    }

    @PostMapping("/face-comparisons")
    Comparison compare(@RequestBody CompareRequest request) {
        return new Comparison(SURE);
    }
}
