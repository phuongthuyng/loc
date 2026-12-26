package vn.loc.notification;

public enum Category {
    MONEY, SECURITY, BUDGET, CREDIT, BILL, SAVINGS, OFFER, GROUP;

    /** Warnings about the account reach the customer whatever the settings say. */
    boolean canBeMuted() {
        return this != SECURITY && this != GROUP;
    }
}
