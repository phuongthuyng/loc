package vn.loc.shared;

import java.text.Normalizer;
import java.util.Locale;

/** Banks write names in capitals without accents: Nguyễn Thị Mây is NGUYEN THI MAY. */
public final class Names {

    private Names() {
    }

    public static boolean same(String a, String b) {
        return plain(a).equals(plain(b));
    }

    public static String plain(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }
}
