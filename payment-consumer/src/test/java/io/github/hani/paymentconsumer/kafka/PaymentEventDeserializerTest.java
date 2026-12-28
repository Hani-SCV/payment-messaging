package io.github.hani.paymentconsumer.kafka;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PaymentEventDeserializerTest {

    static final String EVENT = """
        {
          "eventId": "event-001",
          "eventType": "PAYMENT_COMPLETED",
          "aggregateType": "PAYMENT",
          "aggregateId": "payment-001",
          "occurredAt": "2025-11-18T12:34:56.123456",
          "payload": {
            "eventType": "PAYMENT_COMPLETED",
            "paymentId": "payment-001",
            "orderId": "order-001",
            "provider": "ALIPAY",
            "externalTransactionId": "trade-001",
            "amount": 88.80,
            "currency": "CNY"
          }
        }
        """;

    private final PaymentEventDeserializer deserializer =
        new PaymentEventDeserializer(JsonMapper.builder().build());

    @Test
    void Publisher의_JSON_구조를_역직렬화한다() {
        var decoded = deserializer.deserialize(EVENT);

        assertEquals("event-001", decoded.eventId());
        assertEquals("PAYMENT", decoded.aggregateType());
        assertEquals("payment-001", decoded.aggregateId());
        assertEquals(LocalDateTime.parse("2025-11-18T12:34:56.123456"), decoded.occurredAt());
        assertEquals("order-001", decoded.payload().orderId());
        assertEquals(0, new BigDecimal("88.80").compareTo(decoded.payload().amount()));
        assertEquals("CNY", decoded.payload().currency());
    }

    @Test
    void 잘못된_JSON_누락된_필드와_지원하지_않는_이벤트를_거부한다() {
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(null));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize("{"));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize("null"));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(
            EVENT.replace("event-001", "")
        ));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(
            EVENT.replace("PAYMENT_COMPLETED", "PAYMENT_FAILED")
        ));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(
            EVENT.replace("\"paymentId\": \"payment-001\"", "\"paymentId\": \"payment-002\"")
        ));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(
            EVENT.replace("88.80", "88.801")
        ));
        assertThrows(InvalidPaymentEventException.class, () -> deserializer.deserialize(
            EVENT.replace("\"currency\": \"CNY\"", "\"currency\": null")
        ));
    }
}
