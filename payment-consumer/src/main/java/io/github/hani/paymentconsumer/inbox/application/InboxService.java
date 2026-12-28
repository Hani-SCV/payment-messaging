package io.github.hani.paymentconsumer.inbox.application;

import io.github.hani.paymentconsumer.inbox.domain.InboxMessage;
import io.github.hani.paymentconsumer.inbox.infrastructure.InboxMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InboxService {

    private final InboxMessageRepository inboxMessageRepository;

    @Transactional
    public boolean process(
        String consumerName,
        String eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        Runnable handler
    ) {
        if (inboxMessageRepository.existsByConsumerNameAndEventId(
            consumerName,
            eventId
        )) {
            return false;
        }

        InboxMessage inboxMessage = new InboxMessage(
            consumerName,
            eventId,
            eventType,
            aggregateType,
            aggregateId
        );

        inboxMessageRepository.saveAndFlush(inboxMessage);

        handler.run();

        return true;
    }
}
