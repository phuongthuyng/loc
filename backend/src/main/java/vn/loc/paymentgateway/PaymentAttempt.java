package vn.loc.paymentgateway;

import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.bank.BankOrderStatus;

record PaymentAttempt(UUID id, UUID paymentId, int attemptNo, Method method, BankOrderStatus status, String reference,
        UUID payerAccountId, String failureCode, OffsetDateTime createdAt) {

    enum Method {
        VIETQR, LOC
    }
}
