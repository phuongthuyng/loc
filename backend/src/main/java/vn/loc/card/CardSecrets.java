package vn.loc.card;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;
import vn.loc.shared.SecretBox;

/** Makes card numbers and security codes. The numbers start with 0000, so no real card can ever have them. */
@Component
class CardSecrets {

    private static final String PREFIX = "0000";
    private static final int LENGTH = 16;

    private final SecureRandom random = new SecureRandom();
    private final SecretBox box;

    CardSecrets(SecretBox box) {
        this.box = box;
    }

    String newNumber() {
        var digits = new StringBuilder(PREFIX);
        while (digits.length() < LENGTH - 1) {
            digits.append(random.nextInt(10));
        }
        return digits.append(checkDigit(digits.toString())).toString();
    }

    String encrypt(String number) {
        return box.encrypt(number);
    }

    String decrypt(Card card) {
        return box.decrypt(card.numberEncrypted());
    }

    String hash(String number) {
        return box.fingerprint("card." + number);
    }

    /** Calculated again each time, so the code itself is never stored. */
    String securityCode(String number, String expiry) {
        long value = Long.parseLong(box.fingerprint("cvv." + number + "." + expiry).substring(0, 12), 16);
        return "%03d".formatted(value % 1000);
    }

    /** Luhn: lets a form notice a mistyped digit. */
    static int checkDigit(String digits) {
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            int weighted = i % 2 == 0 ? digit * 2 : digit;
            sum += weighted > 9 ? weighted - 9 : weighted;
        }
        return (10 - sum % 10) % 10;
    }
}
