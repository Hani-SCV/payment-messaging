package io.github.hani.paymentconsumer.kafka;

import java.math.BigDecimal;

public record PaymentCompletedPayload(
    String eventType,
    String paymentId,
    String orderId,
    String provider,
    String externalTransactionId,
    BigDecimal amount,
    String currency
) {
}
