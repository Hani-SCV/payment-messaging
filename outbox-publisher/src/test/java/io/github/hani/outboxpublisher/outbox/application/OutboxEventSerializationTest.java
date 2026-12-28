package io.github.hani.outboxpublisher.outbox.application;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import io.github.hani.outboxpublisher.outbox.infrastructure.OutboxMessageRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxEventSerializationTest {

    @Test
    @SuppressWarnings("unchecked")
    void Kafka_메시지의_payload는_원래_JSON_객체다() throws Exception {
        var mapper = JsonMapper.builder().build();
        var claims = mock(OutboxClaimService.class);
        var results = mock(OutboxResultService.class);
        var repository = mock(OutboxMessageRepository.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        var message = mock(OutboxMessage.class);

        when(claims.claim(anyString(), eq(10))).thenReturn(List.of(1L));
        when(repository.findById(1L)).thenReturn(Optional.of(message));
        when(message.getEventId()).thenReturn("event-001");
        when(message.getEventType()).thenReturn("PAYMENT_COMPLETED");
        when(message.getAggregateType()).thenReturn("PAYMENT");
        when(message.getAggregateId()).thenReturn("payment-001");
        when(message.getCreatedAt()).thenReturn(LocalDateTime.parse("2025-11-18T12:34:56"));
        when(message.getPayload()).thenReturn(new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
            {"eventType":"PAYMENT_COMPLETED","paymentId":"payment-001","orderId":"order-001",
             "provider":"ALIPAY","externalTransactionId":"trade-001","amount":88.80,"currency":"CNY"}
            """));
        when(kafka.send(eq("payment-events"), eq("payment-001"), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        var publisher = new OutboxPublishService(claims, results, repository, kafka, mapper);
        ReflectionTestUtils.setField(publisher, "batchSize", 10);
        ReflectionTestUtils.setField(publisher, "topic", "payment-events");
        ReflectionTestUtils.setField(publisher, "sendTimeoutSeconds", 10);
        publisher.publishBatch();

        var json = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("payment-events"), eq("payment-001"), json.capture());
        var event = mapper.readTree(json.getValue());
        assertEquals("event-001", event.get("eventId").asString());
        assertEquals("PAYMENT_COMPLETED", event.get("eventType").asString());
        assertEquals("PAYMENT", event.get("aggregateType").asString());
        assertEquals("payment-001", event.get("aggregateId").asString());
        assertEquals("2025-11-18T12:34:56", event.get("occurredAt").asString());
        assertEquals("order-001", event.get("payload").get("orderId").asString());
        assertEquals("CNY", event.get("payload").get("currency").asString());
        assertTrue(event.get("payload").get("amount").isNumber());
    }
}
