package vn.loc.identity;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.HttpStatus;
import vn.loc.shared.ApiException;

/** The PINs that somebody would try first. */
final class PinRules {

    private static final List<DateTimeFormatter> BIRTHDAYS = List.of(DateTimeFormatter.ofPattern("ddMMyy"),
            DateTimeFormatter.ofPattern("yyMMdd"), DateTimeFormatter.ofPattern("MMddyy"));

    private PinRules() {
    }

    /** @param birthDate null when it is not known */
    static void check(String pin, LocalDate birthDate) {
        boolean oneDigit = pin.chars().distinct().count() == 1;
        boolean inOrder = "01234567890".contains(pin) || "09876543210".contains(pin);
        boolean birthday = birthDate != null && BIRTHDAYS.stream().anyMatch(format -> format.format(birthDate).equals(pin));
        if (oneDigit || inOrder || birthday) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "pin_too_easy", "Choose a PIN that is harder to guess");
        }
    }
}
