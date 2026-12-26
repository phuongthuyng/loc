package vn.loc.paymentgateway;

import java.util.UUID;
import vn.loc.wallet.PaySource;

/**
 * A customer who pays with Lộc.
 *
 * @param cardId  the debit card to use, which takes its money from the account; null for none
 * @param voucher null for none
 */
record Payer(UUID userId, PaySource source, UUID cardId, String voucher) {
}
