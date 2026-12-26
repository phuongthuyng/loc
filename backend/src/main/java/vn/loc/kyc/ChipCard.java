package vn.loc.kyc;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.http.HttpStatus;
import vn.loc.shared.ApiException;
import vn.loc.shared.Vietnam;

/**
 * What the QR code on the front of a Vietnamese citizen card says:
 * {@code number|old number|name|birth date|sex|address|issue date}, with dates as ddMMyyyy.
 */
record ChipCard(String number, String fullName, LocalDate birthDate, String address, LocalDate issuedOn) {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final int[] RENEWAL_AGES = {25, 40, 60};
    private static final int MIN_AGE = 15;

    static ChipCard parse(String code) {
        String[] parts = code.split("\\|", -1);
        if (parts.length < 7 || !parts[0].matches("\\d{12}") || parts[2].isBlank() || parts[2].length() > 100 || parts[5].length() > 200) {
            throw unreadable();
        }
        try {
            ChipCard card = new ChipCard(parts[0], parts[2].strip(), LocalDate.parse(parts[3], DATE), parts[5].strip(),
                    LocalDate.parse(parts[6], DATE));
            if (card.birthDate.plusYears(MIN_AGE).isAfter(Vietnam.today())) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "too_young", "Customers are at least " + MIN_AGE);
            }
            return card;
        } catch (DateTimeException e) {
            throw unreadable();
        }
    }

    /** A card is renewed at 25, 40 and 60. One from the last two years before such a birthday lasts until the next one. */
    LocalDate expiresOn() {
        for (int age : RENEWAL_AGES) {
            LocalDate birthday = birthDate.plusYears(age);
            if (issuedOn.isBefore(birthday.minusYears(2))) {
                return birthday;
            }
        }
        return null;
    }

    static String mask(String number) {
        return number.substring(0, 3) + " *** *** " + number.substring(9);
    }

    private static ApiException unreadable() {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "card_unreadable", "This is not the code of a citizen card");
    }
}
