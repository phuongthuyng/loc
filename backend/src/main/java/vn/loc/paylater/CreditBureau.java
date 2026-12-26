package vn.loc.paylater;

/** The national credit information centre. */
public interface CreditBureau {

    /** @return false when the person has overdue debt somewhere */
    boolean isClean(String cardNumber);

    /** Repeating it changes nothing. */
    void reportOverdue(String cardNumber);
}
