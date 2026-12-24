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

        // UNIQUE 제약조건 충돌을 비즈니스 처리 전에 확인
        inboxMessageRepository.saveAndFlush(inboxMessage);

        // 같은 트랜잭션 안에서 비즈니스 로직 실행
        handler.run();

        return true;
    }
}
