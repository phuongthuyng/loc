package vn.loc.finance;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import vn.loc.shared.Names;

/** The first guess for a payment. Customers can correct it, and their choice is remembered. */
final class Categories {

    /** Words as they appear in names without accents. */
    private static final Map<Category, Pattern> WORDS = Map.of(
            Category.FOOD, words("HIGHLANDS|PHUC LONG|COFFEE|CAFE|CA PHE|TRA SUA|KFC|LOTTERIA|JOLLIBEE|QUAN AN|NHA HANG|COM TAM|PHO"),
            Category.SHOPPING, words("WINMART|CO OPMART|BACH HOA XANH|SHOPEE|LAZADA|TIKI|UNIQLO"),
            Category.BILLS, words("EVN|DIEN LUC|CAP NUOC|VNPT|VIETTEL|FPT TELECOM|MOBIFONE|VINAPHONE"),
            Category.TRANSPORT, words("GRAB|XANH SM|BE GROUP|PETROLIMEX|PVOIL|VIETNAM AIRLINES|VIETJET"),
            Category.HEALTH, words("NHA THUOC|PHARMACITY|LONG CHAU|BENH VIEN|PHONG KHAM"),
            Category.ENTERTAINMENT, words("CGV|LOTTE CINEMA|NETFLIX|SPOTIFY"));

    private Categories() {
    }

    static Optional<Category> byName(String name) {
        String plain = Names.plain(name);
        return WORDS.entrySet().stream().filter(e -> e.getValue().matcher(plain).find()).map(Map.Entry::getKey).findFirst();
    }

    /** By merchant category code, which every shop with a card terminal has. */
    static Category byCode(String code) {
        return switch (Integer.parseInt(code)) {
            case 5441, 5462, 5499, 5811, 5812, 5813, 5814 -> Category.FOOD;
            case 5200, 5300, 5310, 5311, 5331, 5399, 5411, 5611, 5621, 5651, 5661, 5691, 5699, 5712, 5732, 5942, 5977 -> Category.SHOPPING;
            case 4812, 4814, 4899, 4900 -> Category.BILLS;
            case 4111, 4112, 4121, 4131, 4511, 4784, 5541, 5542, 7523 -> Category.TRANSPORT;
            case 5912, 8011, 8021, 8062, 8099 -> Category.HEALTH;
            case 5815, 5816, 7832, 7841, 7922, 7996, 7997 -> Category.ENTERTAINMENT;
            default -> Category.OTHER;
        };
    }

    private static Pattern words(String alternatives) {
        return Pattern.compile("\\b(" + alternatives + ")\\b");
    }
}
