package vn.loc.paymentgateway;

import java.text.Normalizer;
import java.util.Locale;

/** Banks write names in capitals without accents: Nguyễn Thị Mây is NGUYEN THI MAY. */
final class Names {

    private Names() {
    }

    static boolean same(String a, String b) {
        return plain(a).equals(plain(b));
    }

    private static String plain(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }
}
