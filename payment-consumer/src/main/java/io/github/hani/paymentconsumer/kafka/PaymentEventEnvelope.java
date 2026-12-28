package io.github.hani.paymentconsumer.kafka;

import java.time.LocalDateTime;

public record PaymentEventEnvelope(
    String eventId,
    String eventType,
    String aggregateType,
    String aggregateId,
    LocalDateTime occurredAt,
    PaymentCompletedPayload payload
) {
}
