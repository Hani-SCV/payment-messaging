package io.github.hani.outboxpublisher.outbox.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import io.github.hani.outboxpublisher.outbox.infrastructure.OutboxMessageRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublishServiceTest {

    @Mock
    private OutboxClaimService outboxClaimService;

    @Mock
    private OutboxResultService outboxResultService;

    @Mock
    private OutboxMessageRepository outboxMessageRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private OutboxMessage message;

    private OutboxPublishService outboxPublishService;

    @BeforeEach
    void setUp() {
        outboxPublishService = new OutboxPublishService(
            outboxClaimService,
            outboxResultService,
            outboxMessageRepository,
            kafkaTemplate,
            objectMapper
        );

        ReflectionTestUtils.setField(
            outboxPublishService,
            "batchSize",
            10
        );

        ReflectionTestUtils.setField(
            outboxPublishService,
            "topic",
            "payment-events"
        );

        ReflectionTestUtils.setField(
            outboxPublishService,
            "sendTimeoutSeconds",
            10
        );
    }

    @Test
    void Kafka_ACK를_받으면_PUBLISHED로_변경한다() throws Exception {
        prepareMessage();

        when(outboxClaimService.claim(anyString(), eq(10)))
            .thenReturn(List.of(1L));

        when(kafkaTemplate.send(
            eq("payment-events"),
            eq("PAYMENT-1"),
            anyString()
        )).thenReturn(CompletableFuture.completedFuture(null));

        when(outboxResultService.markPublished(
            eq(1L),
            anyString()
        )).thenReturn(true);

        outboxPublishService.publishBatch();

        verify(kafkaTemplate).send(
            eq("payment-events"),
            eq("PAYMENT-1"),
            eq("serialized-event")
        );

        ArgumentCaptor<String> publisherIdCaptor =
            ArgumentCaptor.forClass(String.class);

        verify(outboxClaimService).claim(
            publisherIdCaptor.capture(),
            eq(10)
        );

        verify(outboxResultService).markPublished(
            1L,
            publisherIdCaptor.getValue()
        );

        verify(outboxResultService, never())
            .markFailed(anyLong(), anyString(), anyString());
    }

    @Test
    void Kafka_발행에_실패하면_PUBLISHED가_아닌_FAILED_처리를_요청한다()
        throws Exception {

        prepareMessage();

        when(outboxClaimService.claim(anyString(), eq(10)))
            .thenReturn(List.of(1L));

        when(kafkaTemplate.send(
            eq("payment-events"),
            eq("PAYMENT-1"),
            anyString()
        )).thenReturn(
            CompletableFuture.failedFuture(
                new RuntimeException("broker unavailable")
            )
        );

        outboxPublishService.publishBatch();

        verify(outboxResultService, never())
            .markPublished(anyLong(), anyString());

        ArgumentCaptor<String> errorCaptor =
            ArgumentCaptor.forClass(String.class);

        verify(outboxResultService).markFailed(
            eq(1L),
            anyString(),
            errorCaptor.capture()
        );

        assertTrue(
            errorCaptor.getValue().contains("broker unavailable"),
            errorCaptor.getValue()
        );
    }

    @Test
    void Kafka_응답이_Timeout되면_실패_처리한다() throws Exception {
        prepareMessage();

        when(outboxClaimService.claim(anyString(), eq(10)))
            .thenReturn(List.of(1L));

        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future =
            mock(CompletableFuture.class);

        when(kafkaTemplate.send(
            eq("payment-events"),
            eq("PAYMENT-1"),
            anyString()
        )).thenReturn(future);

        when(future.get(10, TimeUnit.SECONDS))
            .thenThrow(new TimeoutException("Kafka response timeout"));

        outboxPublishService.publishBatch();

        verify(outboxResultService, never())
            .markPublished(anyLong(), anyString());

        verify(outboxResultService).markFailed(
            eq(1L),
            anyString(),
            contains("Kafka response timeout")
        );
    }

    @Test
    void Claim된_메시지가_없으면_Kafka를_발행하지_않는다() {
        when(outboxClaimService.claim(anyString(), eq(10)))
            .thenReturn(List.of());

        outboxPublishService.publishBatch();

        verifyNoInteractions(outboxMessageRepository);
        verifyNoInteractions(kafkaTemplate);
        verifyNoInteractions(outboxResultService);
    }

    private void prepareMessage() throws Exception {
        when(outboxMessageRepository.findById(1L))
            .thenReturn(Optional.of(message));

        when(message.getAggregateId()).thenReturn("PAYMENT-1");
        when(message.getEventId()).thenReturn("event-1");
        when(message.getEventType()).thenReturn("PAYMENT_APPROVED");
        when(message.getAggregateType()).thenReturn("PAYMENT");
        when(message.getCreatedAt())
            .thenReturn(LocalDateTime.now(ZoneOffset.UTC));
        when(message.getPayload()).thenReturn(mock(JsonNode.class));

        when(objectMapper.readTree(anyString()))
            .thenReturn(mock(tools.jackson.databind.JsonNode.class));

        when(objectMapper.writeValueAsString(anyMap()))
            .thenReturn("serialized-event");
    }
}
