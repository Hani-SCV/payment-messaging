package io.github.hani.outboxpublisher.outbox.application;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import io.github.hani.outboxpublisher.outbox.infrastructure.OutboxMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OutboxResultService {

    private final OutboxMessageRepository outboxMessageRepository;

    @Value("${outbox.publisher.max-retries:5}")
    private int maxRetries;

    @Value("${outbox.publisher.base-backoff-seconds:2}")
    private int baseBackoffSeconds;

    @Transactional
    public boolean markPublished(Long messageId, String publisherId) {
        OutboxMessage message = findMessage(messageId);

        return message.markPublished(publisherId);
    }

    @Transactional
    public boolean markFailed(
        Long messageId,
        String publisherId,
        String error
    ) {
        OutboxMessage message = findMessage(messageId);

        return message.markFailed(
            publisherId,
            error,
            maxRetries,
            baseBackoffSeconds
        );
    }

    private OutboxMessage findMessage(Long messageId) {
        return outboxMessageRepository.findById(messageId)
            .orElseThrow(() -> new IllegalStateException(
                "Outbox 메시지를 찾을 수 없습니다. id=" + messageId
            ));
    }
}