
package io.github.hani.paymentapi.outbox.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

@Entity
@Table(name = "outbox_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 40, unique = true)
    private String eventId;

    @Column(name = "deduplication_key", nullable = false, length = 120)
    private String deduplicationKey;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "aggregate_type", nullable = false, length = 40)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 40)
    private String aggregateId;

    @Column(name = "aggregate_sequence", nullable = false)
    private long aggregateSequence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status = OutboxStatus.PENDING;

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

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public static OutboxMessage create(
        String deduplicationKey,
        String eventType,
        String aggregateType,
        String aggregateId,
        long aggregateSequence,
        JsonNode payload
    ) {
        OutboxMessage message = new OutboxMessage();

        message.eventId = UUID.randomUUID().toString();
        message.deduplicationKey = deduplicationKey;
        message.eventType = eventType;
        message.aggregateType = aggregateType;
        message.aggregateId = aggregateId;
        message.aggregateSequence = aggregateSequence;
        message.payload = payload;
        message.status = OutboxStatus.PENDING;

        return message;
    }
}
