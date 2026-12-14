package io.github.hani.outboxpublisher.outbox.infrastructure;

import io.github.hani.outboxpublisher.outbox.domain.OutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxMessageRepository
    extends JpaRepository<OutboxMessage, Long> {

    @Query(value = """
        SELECT candidate.*
        FROM outbox_messages candidate
        WHERE
            (
                (
                    candidate.status = 'PENDING'
                    AND (
                        candidate.next_retry_at IS NULL
                        OR candidate.next_retry_at <= UTC_TIMESTAMP(6)
                    )
                )
                OR
                (
                    candidate.status = 'PROCESSING'
                    AND candidate.locked_until <= UTC_TIMESTAMP(6)
                )
            )
            AND NOT EXISTS (
                SELECT 1
                FROM outbox_messages earlier
                WHERE earlier.aggregate_type = candidate.aggregate_type
                  AND earlier.aggregate_id = candidate.aggregate_id
                  AND earlier.aggregate_sequence < candidate.aggregate_sequence
                  AND earlier.status <> 'PUBLISHED'
            )
        ORDER BY candidate.id ASC
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxMessage> findClaimableMessages(
        @Param("batchSize") int batchSize
    );
}