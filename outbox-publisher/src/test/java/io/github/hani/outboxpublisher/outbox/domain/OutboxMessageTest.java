
package io.github.hani.outboxpublisher.outbox.domain;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class OutboxMessageTest {

    @Test
    void PENDING_메시지를_Claim하면_PROCESSING으로_변경한다() {
        OutboxMessage message = createMessage(OutboxStatus.PENDING);

        boolean claimed = message.claim("publisher-1", 60, 5);

        assertTrue(claimed);
        assertEquals(OutboxStatus.PROCESSING, message.getStatus());
        assertEquals("publisher-1", message.getLockedBy());
        assertNotNull(message.getLockedUntil());
        assertNull(message.getNextRetryAt());
        assertEquals(0, message.getRetryCount());
    }

    @Test
    void Lease가_만료된_메시지를_재Claim하면_재시도_횟수가_증가한다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        boolean claimed = message.claim("publisher-2", 60, 5);

        assertTrue(claimed);
        assertEquals(OutboxStatus.PROCESSING, message.getStatus());
        assertEquals(1, message.getRetryCount());
        assertEquals("publisher-2", message.getLockedBy());
    }

    @Test
    void Lease_만료로_최대_재시도_횟수에_도달하면_FAILED로_변경한다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "retryCount", 4);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        boolean claimed = message.claim("publisher-2", 60, 5);

        assertFalse(claimed);
        assertEquals(OutboxStatus.FAILED, message.getStatus());
        assertEquals(5, message.getRetryCount());
        assertEquals("Publisher lease expired", message.getLastError());
        assertNull(message.getLockedBy());
        assertNull(message.getLockedUntil());
    }

    @Test
    void Kafka_발행에_성공하면_PUBLISHED로_변경한다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");
        ReflectionTestUtils.setField(
            message, "lockedUntil",
            LocalDateTime.now(ZoneOffset.UTC).plusSeconds(60)
        );

        boolean published = message.markPublished("publisher-1");

        assertTrue(published);
        assertEquals(OutboxStatus.PUBLISHED, message.getStatus());
        assertNotNull(message.getPublishedAt());
        assertNull(message.getLockedBy());
        assertNull(message.getLockedUntil());
    }

    @Test
    void 다른_Publisher는_PUBLISHED로_변경할_수_없다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        boolean published = message.markPublished("publisher-2");

        assertFalse(published);
        assertEquals(OutboxStatus.PROCESSING, message.getStatus());
        assertNull(message.getPublishedAt());
        assertEquals("publisher-1", message.getLockedBy());
    }

    @Test
    void 발행에_실패하면_PENDING으로_변경하고_재시도_시간을_설정한다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);

        boolean failed = message.markFailed(
            "publisher-1",
            "broker unavailable",
            5,
            2
        );

        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC);

        assertTrue(failed);
        assertEquals(OutboxStatus.PENDING, message.getStatus());
        assertEquals(1, message.getRetryCount());
        assertEquals("broker unavailable", message.getLastError());

        assertNotNull(message.getNextRetryAt());
        assertFalse(message.getNextRetryAt().isBefore(before.plusSeconds(1)));
        assertFalse(message.getNextRetryAt().isAfter(after.plusSeconds(2)));

        assertNull(message.getLockedBy());
        assertNull(message.getLockedUntil());
    }

    @Test
    void 발행_실패로_최대_재시도_횟수에_도달하면_FAILED로_변경한다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "retryCount", 4);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        boolean failed = message.markFailed(
            "publisher-1",
            "broker unavailable",
            5,
            2
        );

        assertTrue(failed);
        assertEquals(OutboxStatus.FAILED, message.getStatus());
        assertEquals(5, message.getRetryCount());
        assertEquals("broker unavailable", message.getLastError());
        assertNull(message.getNextRetryAt());
        assertNull(message.getLockedBy());
        assertNull(message.getLockedUntil());
    }

    @Test
    void 에러_메시지는_1000자를_초과하지_않는다() {
        OutboxMessage message = createMessage(OutboxStatus.PROCESSING);
        ReflectionTestUtils.setField(message, "lockedBy", "publisher-1");

        String error = "x".repeat(1500);

        message.markFailed("publisher-1", error, 5, 2);

        assertEquals(1000, message.getLastError().length());
    }

    private OutboxMessage createMessage(OutboxStatus status) {
        OutboxMessage message = new OutboxMessage();

        ReflectionTestUtils.setField(message, "status", status);
        ReflectionTestUtils.setField(message, "retryCount", 0);

        return message;
    }
}
