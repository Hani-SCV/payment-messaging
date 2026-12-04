package io.github.hani.outboxpublisher.outbox.domain;

import jakarta.persistence.*;
import java.util.concurrent.ThreadLocalRandom;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "outbox_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", length = 40, unique = true)
    private String eventId;

    @Column(name = "deduplication_key", nullable = false, length = 120)
    private String deduplicationKey;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "aggregate_type", nullable = false, length = 40)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 40)
    private String aggregateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "locked_by", length = 100)
    private String lockedBy;

    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    public boolean claim(
        String publisherId,
        int leaseSeconds,
        int maxRetries
    ) {
        // 이전 Publisher가 Lease를 만료시킨 경우 재시도로 계산
        if (status == OutboxStatus.PROCESSING) {
            retryCount++;

            if (retryCount >= maxRetries) {
                fail("Publisher lease expired");
                return false;
            }
        }

        status = OutboxStatus.PROCESSING;
        lockedBy = publisherId;
        lockedUntil = LocalDateTime.now(ZoneOffset.UTC)
            .plusSeconds(leaseSeconds);
        nextRetryAt = null;

        return true;
    }

    public boolean markPublished(String publisherId) {
        if (!isOwnedBy(publisherId)) {
            return false;
        }

        status = OutboxStatus.PUBLISHED;
        publishedAt = LocalDateTime.now(ZoneOffset.UTC);

        clearLease();

        return true;
    }

    public boolean markFailed(
        String publisherId,
        String error,
        int maxRetries,
        int baseBackoffSeconds
    ) {
        if (!isOwnedBy(publisherId)) {
            return false;
        }

        retryCount++;

        lastError = truncate(error);

        if (retryCount >= maxRetries) {
            fail(lastError);
            return true;
        }

        status = OutboxStatus.PENDING;

        long backoffSeconds = Math.min(
            (long) baseBackoffSeconds * (1L << Math.min(retryCount - 1, 20)),
            300L
        );

        nextRetryAt = LocalDateTime.now(ZoneOffset.UTC)
                .plusSeconds(calculateRetryDelay(baseBackoffSeconds));

        clearLease();

        return true;
    }

    private boolean isOwnedBy(String publisherId) {
        return status == OutboxStatus.PROCESSING
            && publisherId.equals(lockedBy);
    }

    private void fail(String error) {
        status = OutboxStatus.FAILED;
        lastError = truncate(error);
        nextRetryAt = null;
        clearLease();
    }

    private void clearLease() {
        lockedBy = null;
        lockedUntil = null;
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }

        return value.length() > 1000
            ? value.substring(0, 1000)
            : value;
    }

    private long calculateRetryDelay(int baseBackoffSeconds) {
        long cap = baseBackoffSeconds;

        for (int i = 1; i < retryCount && cap < 300; i++) {
            cap = Math.min(cap * 2, 300);
        }

        long minDelay = cap / 2;

        return ThreadLocalRandom.current()
                .nextLong(minDelay, cap + 1);
    }
}