package io.github.hani.paymentconsumer.kafka;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class PaymentEventDeserializer {

    private final ObjectMapper objectMapper;

    public PaymentEventDeserializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public PaymentEventEnvelope deserialize(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidPaymentEventException("결제 이벤트 값이 비어 있습니다.");
        }
        try {
            PaymentEventEnvelope event = objectMapper.readValue(value, PaymentEventEnvelope.class);
            if (event == null || !validText(event.eventId(), 40)
                || !validText(event.eventType(), 40)
                || !validText(event.aggregateType(), 40)
                || !validText(event.aggregateId(), 40)
                || event.occurredAt() == null
                || event.payload() == null) {
                throw new InvalidPaymentEventException("이벤트 필수 필드가 유효하지 않습니다.");
            }
            if (!"PAYMENT_COMPLETED".equals(event.eventType())
                || !"PAYMENT".equals(event.aggregateType())) {
                throw new InvalidPaymentEventException("지원하지 않는 이벤트 유형입니다.");
            }

            PaymentCompletedPayload payload = event.payload();
            if (payload == null || !event.eventType().equals(payload.eventType())
                || !event.aggregateId().equals(payload.paymentId())
                || !validText(payload.orderId(), 40)
                || !validText(payload.provider(), 24)
                || !validText(payload.externalTransactionId(), 80)
                || payload.amount() == null || payload.amount().signum() <= 0
                || payload.amount().scale() > 2 || payload.amount().precision() > 12
                || (long) payload.amount().precision() - payload.amount().scale() > 10
                || payload.currency() == null || !payload.currency().matches("[A-Z]{3}")) {
                throw new InvalidPaymentEventException("결제 완료 payload가 유효하지 않습니다.");
            }
            return event;
        } catch (InvalidPaymentEventException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new InvalidPaymentEventException("결제 이벤트 JSON을 읽을 수 없습니다.");
        }
    }

    private boolean validText(String value, int maxLength) {
        return value != null && !value.isBlank() && value.length() <= maxLength;
    }

}
