package vn.loc.paymentgateway;

import java.util.UUID;
import vn.loc.wallet.PaySource;

/**
 * A customer who pays with Lộc.
 *
 * @param cardId  the debit card to use, which takes its money from the account; null for none
 * @param voucher null for none
 * @param installments how many months the customer takes to pay an order that Lộc pays now; null to pay with own money
 */
record Payer(UUID userId, PaySource source, UUID cardId, String voucher, Integer installments) {
}
