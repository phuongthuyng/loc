package vn.loc.billing;

import java.util.Map;
import java.util.Optional;

/** Companies that can be paid. The code is also what the bank knows them by. */
enum Provider {
    EVNHCM(Category.ELECTRICITY, "Điện lực TP.HCM"),
    EVNHN(Category.ELECTRICITY, "Điện lực Hà Nội"),
    EVNSPC(Category.ELECTRICITY, "Điện lực miền Nam"),
    SAWACO(Category.WATER, "Cấp nước Sài Gòn"),
    HAWACOM(Category.WATER, "Nước sạch Hà Nội"),
    FPT(Category.INTERNET, "FPT Telecom"),
    VNPT(Category.INTERNET, "VNPT Internet"),
    VTNET(Category.INTERNET, "Viettel Internet"),
    VTPOST(Category.MOBILE, "Viettel trả sau"),
    VINAPOST(Category.MOBILE, "VinaPhone trả sau"),
    MOBIPOST(Category.MOBILE, "MobiFone trả sau"),
    SCHOOL(Category.TUITION, "Học phí trường công lập"),
    UNI(Category.TUITION, "Học phí đại học"),
    CONDO(Category.APARTMENT, "Phí quản lý chung cư"),
    BUSTICKET(Category.TICKET, "Vé xe khách"),
    TRAIN(Category.TICKET, "Vé tàu Đường sắt Việt Nam"),
    CABLE(Category.OTHER, "Truyền hình cáp"),
    WASTE(Category.OTHER, "Phí vệ sinh môi trường"),
    VIETTEL(Category.PREPAID, "Viettel"),
    VINAPHONE(Category.PREPAID, "VinaPhone"),
    MOBIFONE(Category.PREPAID, "MobiFone"),
    VNMOBILE(Category.PREPAID, "Vietnamobile");

    enum Category {
        ELECTRICITY, WATER, INTERNET, MOBILE, TUITION, APARTMENT, TICKET, OTHER, PREPAID
    }

    private static final Map<Provider, String> PREFIXES = Map.of(
            VIETTEL, "032 033 034 035 036 037 038 039 086 096 097 098",
            VINAPHONE, "081 082 083 084 085 088 091 094",
            MOBIFONE, "070 076 077 078 079 089 090 093",
            VNMOBILE, "052 056 058 092");

    final Category category;
    final String displayName;

    Provider(Category category, String displayName) {
        this.category = category;
        this.displayName = displayName;
    }

    /** The company that gave out a number. People may have moved to another one since, which only that company knows. */
    static Optional<Provider> ofPhone(String phone) {
        return PREFIXES.entrySet().stream().filter(e -> e.getValue().contains(phone.substring(0, 3))).map(Map.Entry::getKey).findFirst();
    }
}
