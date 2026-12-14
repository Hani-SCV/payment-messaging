
package io.github.hani.outboxpublisher.outbox.infrastructure;

import io.github.hani.outboxpublisher.outbox.application.OutboxClaimService;
import io.github.hani.outboxpublisher.support.AbstractMySqlIntegrationTest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
@Import(OutboxClaimService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxClaimServiceIntegrationTest extends AbstractMySqlIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxClaimService outboxClaimService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM outbox_messages");
    }

    @Test
    void PENDING_이벤트를_Claim하면_PROCESSING으로_변경한다() {
        insert("PAYMENT-1", 1, "PENDING");

        Long eventId = findId("event-PAYMENT-1-1");

        List<Long> claimedIds =
            outboxClaimService.claim("publisher-1", 10);

        assertEquals(List.of(eventId), claimedIds);
        assertEquals("PROCESSING", findStatus(eventId));
    }

    @Test
    void Claim하면_Publisher와_Lease가_저장된다() {
        insert("PAYMENT-1", 1, "PENDING");

        Long eventId = findId("event-PAYMENT-1-1");

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);

        outboxClaimService.claim("publisher-1", 10);

        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC);

        assertEquals("publisher-1", findLockedBy(eventId));

        LocalDateTime lockedUntil = findLockedUntil(eventId);

        assertTrue(
            lockedUntil.isAfter(before.plusSeconds(9)),
            "before=" + before + ", lockedUntil=" + lockedUntil
        );

        assertTrue(
            lockedUntil.isBefore(after.plusSeconds(61)),
            "after=" + after + ", lockedUntil=" + lockedUntil
        );
    }

    @Test
    void 이미_Claim한_이벤트는_다시_Claim하지_않는다() {
        insert("PAYMENT-1", 1, "PENDING");

        List<Long> first =
            outboxClaimService.claim("publisher-1", 10);

        List<Long> second =
            outboxClaimService.claim("publisher-2", 10);

        assertEquals(1, first.size());
        assertTrue(
            second.isEmpty(),
            "first=" + first + ", second=" + second
        );
    }

    @Test
    void Lease가_만료된_PROCESSING_이벤트를_재Claim한다() {
        insert("PAYMENT-1", 1, "PROCESSING");

        Long eventId = findId("event-PAYMENT-1-1");

        jdbcTemplate.update("""
            UPDATE outbox_messages
            SET locked_by = ?,
                locked_until = DATE_SUB(
                    UTC_TIMESTAMP(6),
                    INTERVAL 10 SECOND
                )
            WHERE id = ?
            """,
            "publisher-old",
            eventId
        );

        List<Long> claimedIds =
            outboxClaimService.claim("publisher-new", 10);

        assertEquals(List.of(eventId), claimedIds);
        assertEquals("PROCESSING", findStatus(eventId));
        assertEquals("publisher-new", findLockedBy(eventId));
        assertEquals(1, findRetryCount(eventId));
    }

    @Test
    void 재시도_한도에_도달한_Lease_만료_이벤트는_FAILED가_된다() {
        insert("PAYMENT-1", 1, "PROCESSING");

        Long eventId = findId("event-PAYMENT-1-1");

        jdbcTemplate.update("""
            UPDATE outbox_messages
            SET retry_count = 4,
                locked_by = ?,
                locked_until = DATE_SUB(
                    UTC_TIMESTAMP(6),
                    INTERVAL 10 SECOND
                )
            WHERE id = ?
            """,
            "publisher-old",
            eventId
        );

        List<Long> claimedIds =
            outboxClaimService.claim("publisher-new", 10);

        assertTrue(claimedIds.isEmpty());
        assertEquals("FAILED", findStatus(eventId));
        assertEquals(5, findRetryCount(eventId));
    }

    private void insert(
        String aggregateId,
        long sequence,
        String status
    ) {
        jdbcTemplate.update("""
            INSERT INTO outbox_messages (
                event_id,
                deduplication_key,
                event_type,
                aggregate_type,
                aggregate_id,
                aggregate_sequence,
                payload,
                status
            )
            VALUES (?, ?, ?, ?, ?, ?, JSON_OBJECT(), ?)
            """,
            "event-" + aggregateId + "-" + sequence,
            "dedup-" + aggregateId + "-" + sequence,
            "PAYMENT_EVENT",
            "PAYMENT",
            aggregateId,
            sequence,
            status
        );
    }

    private Long findId(String eventId) {
        return jdbcTemplate.queryForObject(
            "SELECT id FROM outbox_messages WHERE event_id = ?",
            Long.class,
            eventId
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
            """
            SELECT locked_until
            FROM outbox_messages
            WHERE id = ?
            """,
            (rs, rowNum) ->
                rs.getObject("locked_until", LocalDateTime.class),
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
}
