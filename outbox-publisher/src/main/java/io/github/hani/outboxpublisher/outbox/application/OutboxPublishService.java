package io.github.hani.outboxpublisher.outbox.application;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import io.github.hani.outboxpublisher.outbox.infrastructure.OutboxMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxPublishService {

    private final OutboxClaimService outboxClaimService;
    private final OutboxResultService outboxResultService;
    private final OutboxMessageRepository outboxMessageRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    private final String publisherId = UUID.randomUUID().toString();

    @Value("${outbox.publisher.batch-size:100}")
    private int batchSize;

    @Value("${outbox.publisher.topic:payment-events}")
    private String topic;

    @Value("${outbox.publisher.send-timeout-seconds:10}")
    private int sendTimeoutSeconds;

    public void publishBatch() {
        List<Long> claimedIds = outboxClaimService.claim(
            publisherId,
            batchSize
        );

        for (Long messageId : claimedIds) {
            publishOne(messageId);
        }
    }

    private void publishOne(Long messageId) {
        OutboxMessage message = outboxMessageRepository.findById(messageId)
            .orElseThrow(() -> new IllegalStateException(
                "Outbox 메시지를 찾을 수 없습니다. id=" + messageId
            ));

        try {
            String event = createEvent(message);

            // Kafka 브로커의 발행 결과를 확인
            kafkaTemplate.send(
                topic,
                message.getAggregateId(),
                event
            ).get(sendTimeoutSeconds, TimeUnit.SECONDS);

            boolean published = outboxResultService.markPublished(
                messageId,
                publisherId
            );

            if (published) {
                log.info(
                    "Outbox 발행 완료. eventId={}, eventType={}",
                    message.getEventId(),
                    message.getEventType()
                );
            } else {
                log.warn(
                    "Outbox Lease 소유권이 변경되어 상태를 갱신하지 못했습니다. id={}",
                    messageId
                );
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            // Lease가 만료되면 다른 Publisher가 재처리할 수 있음
            log.warn("Kafka 발행 대기 중 인터럽트 발생. id={}", messageId, e);

        } catch (Exception e) {
            boolean updated = outboxResultService.markFailed(
                messageId,
                publisherId,
                e.getMessage()
            );

            log.error(
                "Outbox 발행 실패. id={}, retryScheduled={}",
                messageId,
                updated,
                e
            );
        }
    }

    private String createEvent(OutboxMessage message) throws Exception {
        Map<String, Object> event = Map.of(
            "eventId", message.getEventId(),
            "eventType", message.getEventType(),
            "aggregateType", message.getAggregateType(),
            "aggregateId", message.getAggregateId(),
            "occurredAt", message.getCreatedAt().toString(),
            "payload", objectMapper.readTree(message.getPayload().toString())
        );

        return objectMapper.writeValueAsString(event);
    }
}