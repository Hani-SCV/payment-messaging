package io.github.hani.outboxpublisher.outbox.infrastructure;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxMessageRepository
    extends JpaRepository<OutboxMessage, Long> {

    @Query(
        value = """
            SELECT *
            FROM outbox_messages
            WHERE
                (
                    status = 'PENDING'
                    AND (
                        next_retry_at IS NULL
                        OR next_retry_at <= UTC_TIMESTAMP(6)
                    )
                )
                OR
                (
                    status = 'PROCESSING'
                    AND locked_until <= UTC_TIMESTAMP(6)
                )
            ORDER BY id ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """,
        nativeQuery = true
    )
    List<OutboxMessage> findClaimableMessages(
        @Param("batchSize") int batchSize
    );
}