package vn.loc.bank;

/** The last two digits of the receiving account, or of the amount when there is none, choose what goes wrong. */
enum Scenario {
    /** Accepts, then calls back with success. */
    SUCCESS(""),
    /** Refuses right away. */
    REJECT_NOW("01"),
    /** Accepts, then calls back with a refusal. */
    REJECT_LATER("02"),
    /** Moves the money but never calls back. */
    NO_CALLBACK("03"),
    /** Moves the money but answers too late and never calls back. */
    HANG("04"),
    /** Fails the first call without keeping the order, then works. */
    LOST_ONCE("05"),
    /** Sends the same success event twice. */
    DUPLICATE_CALLBACK("06"),
    /** Works, but the statement shows 1,000 less. */
    WRONG_ON_STATEMENT("07"),
    /** Works, but the statement does not show it. */
    MISSING_ON_STATEMENT("08"),
    /** Works, but the statement shows it twice. */
    TWICE_ON_STATEMENT("09");

    private final String suffix;

    Scenario(String suffix) {
        this.suffix = suffix;
    }

    static Scenario of(String digits) {
        for (Scenario scenario : values()) {
            if (!scenario.suffix.isEmpty() && digits.endsWith(scenario.suffix)) {
                return scenario;
            }
        }
        return SUCCESS;
    }
}
