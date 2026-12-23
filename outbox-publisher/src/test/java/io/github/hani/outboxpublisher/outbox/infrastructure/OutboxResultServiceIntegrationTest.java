package io.github.hani.outboxpublisher.outbox.infrastructure;

import io.github.hani.outboxpublisher.outbox.application.OutboxResultService;
import io.github.hani.outboxpublisher.support.AbstractMySqlIntegrationTest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(
    replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import(OutboxResultService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxResultServiceIntegrationTest extends AbstractMySqlIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxResultService outboxResultService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM outbox_messages");
    }

    @Test
    void 발행에_성공하면_PUBLISHED로_변경하고_Lease를_해제한다() {
        Long messageId = insertProcessingMessage("publisher-1");

        boolean result =
            outboxResultService.markPublished(messageId, "publisher-1");

        assertTrue(result);
        assertEquals("PUBLISHED", findStatus(messageId));
        assertNotNull(findPublishedAt(messageId));
        assertNull(findLockedBy(messageId));
        assertNull(findLockedUntil(messageId));
    }

    @Test
    void 발행에_실패하면_PENDING으로_변경하고_재시도_정보를_저장한다() {
        Long messageId = insertProcessingMessage("publisher-1");

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);

        boolean result = outboxResultService.markFailed(
            messageId,
            "publisher-1",
            "Kafka publish failed"
        );

        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC);

        assertTrue(result);
        assertEquals("PENDING", findStatus(messageId));
        assertEquals(1, findRetryCount(messageId));
        assertEquals("Kafka publish failed", findLastError(messageId));
        assertNull(findLockedBy(messageId));
        assertNull(findLockedUntil(messageId));

        LocalDateTime nextRetryAt = findNextRetryAt(messageId);

        assertNotNull(nextRetryAt);
        assertTrue(
            nextRetryAt.isAfter(before.plusSeconds(0)),
            "before=" + before + ", nextRetryAt=" + nextRetryAt
        );
        assertTrue(
            nextRetryAt.isBefore(after.plusSeconds(3)),
            "after=" + after + ", nextRetryAt=" + nextRetryAt
        );
    }

    @Test
    void 재시도_한도에_도달하면_FAILED로_변경한다() {
        Long messageId = insertProcessingMessage("publisher-1");

        jdbcTemplate.update("""
            UPDATE outbox_messages
            SET retry_count = 4
            WHERE id = ?
            """, messageId);

        boolean result = outboxResultService.markFailed(
            messageId,
            "publisher-1",
            "Kafka publish failed"
        );

        assertTrue(result);
        assertEquals("FAILED", findStatus(messageId));
        assertEquals(5, findRetryCount(messageId));
        assertEquals("Kafka publish failed", findLastError(messageId));
        assertNull(findNextRetryAt(messageId));
        assertNull(findLockedBy(messageId));
        assertNull(findLockedUntil(messageId));
    }

    @Test
    void 다른_Publisher가_발행_결과를_변경할_수_없다() {
        Long messageId = insertProcessingMessage("publisher-1");

        boolean published = outboxResultService.markPublished(
            messageId,
            "publisher-2"
        );

        boolean failed = outboxResultService.markFailed(
            messageId,
            "publisher-2",
            "Kafka publish failed"
        );

        assertFalse(published);
        assertFalse(failed);

        assertEquals("PROCESSING", findStatus(messageId));
        assertEquals("publisher-1", findLockedBy(messageId));
        assertEquals(0, findRetryCount(messageId));
        assertNull(findPublishedAt(messageId));
        assertNull(findLastError(messageId));
    }

    private Long insertProcessingMessage(String publisherId) {
        jdbcTemplate.update("""
            INSERT INTO outbox_messages (
                event_id,
                deduplication_key,
                event_type,
                aggregate_type,
                aggregate_id,
                aggregate_sequence,
                payload,
                status,
                locked_by,
                locked_until
            )
            VALUES (
                ?, ?, ?, ?, ?, ?, JSON_OBJECT(), 'PROCESSING',
                ?, DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 60 SECOND)
            )
            """,
            "event-PAYMENT-1-1",
            "dedup-PAYMENT-1-1",
            "PAYMENT_EVENT",
            "PAYMENT",
            "PAYMENT-1",
            1,
            publisherId
        );

        return jdbcTemplate.queryForObject(
            "SELECT id FROM outbox_messages WHERE event_id = ?",
            Long.class,
            "event-PAYMENT-1-1"
        );
    }

    private String findStatus(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT status FROM outbox_messages WHERE id = ?",
            String.class,
            id
        );
    }

    private String findLockedBy(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT locked_by FROM outbox_messages WHERE id = ?",
            String.class,
            id
        );
    }

    private LocalDateTime findLockedUntil(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT locked_until FROM outbox_messages WHERE id = ?",
            (rs, rowNum) ->
                rs.getObject("locked_until", LocalDateTime.class),
            id
        );
    }

    private LocalDateTime findPublishedAt(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT published_at FROM outbox_messages WHERE id = ?",
            (rs, rowNum) ->
                rs.getObject("published_at", LocalDateTime.class),
            id
        );
    }

    private LocalDateTime findNextRetryAt(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT next_retry_at FROM outbox_messages WHERE id = ?",
            (rs, rowNum) ->
                rs.getObject("next_retry_at", LocalDateTime.class),
            id
        );
    }

    private int findRetryCount(Long id) {
        Integer retryCount = jdbcTemplate.queryForObject(
            "SELECT retry_count FROM outbox_messages WHERE id = ?",
            Integer.class,
            id
        );

        return Objects.requireNonNull(retryCount);
    }

    private String findLastError(Long id) {
        return jdbcTemplate.queryForObject(
            "SELECT last_error FROM outbox_messages WHERE id = ?",
            String.class,
            id
        );
    }
}
