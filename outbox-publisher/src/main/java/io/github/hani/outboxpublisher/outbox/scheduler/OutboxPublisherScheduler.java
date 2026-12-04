package io.github.hani.outboxpublisher.outbox.scheduler;

import io.github.hani.outboxpublisher.outbox.application.OutboxPublishService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxPublisherScheduler {

    private final OutboxPublishService outboxPublishService;

    @Scheduled(fixedDelayString = "${outbox.publisher.fixed-delay:1000}")
    public void publish() {
        try {
            outboxPublishService.publishBatch();
        } catch (Exception e) {
            log.error("Outbox Publisher 작업 실패", e);
        }
    }
}