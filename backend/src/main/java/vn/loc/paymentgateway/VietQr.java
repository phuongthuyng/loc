package vn.loc.paymentgateway;

import java.nio.charset.StandardCharsets;
import vn.loc.shared.Money;

/** Builds the text of a one-time VietQR code, which follows the EMVCo merchant QR format. */
final class VietQr {

    private static final String NAPAS = "A000000727";
    /** Not a real bank, so a real banking app cannot send money to this code. */
    private static final String SIMULATED_BANK = "999999";

    private VietQr() {
    }

    static String payload(Money money, String reference) {
        String receiver = field("00", SIMULATED_BANK) + field("01", reference);
        String text = field("00", "01")
                + field("01", "12")
                + field("38", field("00", NAPAS) + field("01", receiver) + field("02", "QRIBFTTA"))
                + field("53", "704")
                + field("54", money.amount().toPlainString())
                + field("58", "VN")
                + field("62", field("08", reference))
                + "6304";
        return text + "%04X".formatted(crc(text));
    }

    private static String field(String id, String value) {
        return id + "%02d".formatted(value.length()) + value;
    }

    /** CRC-16/CCITT-FALSE, as the format requires. */
    static int crc(String text) {
        int crc = 0xFFFF;
        for (byte b : text.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            }
        }
        return crc & 0xFFFF;
    }
}
