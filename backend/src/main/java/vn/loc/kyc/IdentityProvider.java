package vn.loc.kyc;

/** The company that looks at the photos. */
public interface IdentityProvider {

    /** @param faceScore how much the face looks like the one on the card, up to 100 */
    record Result(boolean readable, int faceScore, boolean watchlisted) {
    }

    Result check(String cardNumber, String front, String back, String face);

    /** Compares a new photo with the one from the day the account was opened. */
    int compare(String cardNumber, String knownFace, String face);
}
