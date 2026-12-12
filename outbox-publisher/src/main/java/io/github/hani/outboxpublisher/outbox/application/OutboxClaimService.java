package io.github.hani.outboxpublisher.outbox.application;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import io.github.hani.outboxpublisher.outbox.infrastructure.OutboxMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OutboxClaimService {

    private final OutboxMessageRepository outboxMessageRepository;

    @Value("${outbox.publisher.lease-seconds:60}")
    private int leaseSeconds;

    @Value("${outbox.publisher.max-retries:5}")
    private int maxRetries;

    @Transactional
    public List<Long> claim(String publisherId, int batchSize) {

        // 트랜잭션 FOR UPDATE SKIP LOCKED
        List<OutboxMessage> messages =
            outboxMessageRepository.findClaimableMessages(batchSize);

        List<Long> claimedIds = new ArrayList<>();
        for (OutboxMessage message : messages) {
            if (message.claim(publisherId, leaseSeconds, maxRetries)) {
                claimedIds.add(message.getId());
            }
        }

        return claimedIds;
    }
}