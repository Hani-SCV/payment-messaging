package io.github.hani.paymentconsumer.inbox.infrastructure;

import io.github.hani.paymentconsumer.inbox.domain.InboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboxMessageRepository
    extends JpaRepository<InboxMessage, Long> {

    boolean existsByConsumerNameAndEventId(
        String consumerName,
        String eventId
    );
}