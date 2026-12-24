package vn.loc.bank;

/** The last two digits of the receiving account choose what goes wrong. */
enum Scenario {
    /** Accepts, then calls back with success. */
    SUCCESS(""),
    /** Refuses right away. */
    REJECT_NOW("01"),
    /** Accepts, then calls back with a refusal. */
    REJECT_LATER("02"),
    /** Pays out but never calls back. */
    NO_CALLBACK("03"),
    /** Pays out but answers too late and never calls back. */
    HANG("04"),
    /** Fails the first call without keeping the transfer, then works. */
    LOST_ONCE("05"),
    /** Sends the same success event twice. */
    DUPLICATE_CALLBACK("06");

    private final String suffix;

    Scenario(String suffix) {
        this.suffix = suffix;
    }

    static Scenario of(String accountNo) {
        for (Scenario scenario : values()) {
            if (!scenario.suffix.isEmpty() && accountNo.endsWith(scenario.suffix)) {
                return scenario;
            }
        }
        return SUCCESS;
    }
}
