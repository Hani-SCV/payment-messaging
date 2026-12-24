package io.github.hani.paymentconsumer.inbox.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(
    name = "inbox_messages",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_inbox_consumer_event",
            columnNames = {"consumer_name", "event_id"}
        )
    },
    indexes = {
        @Index(
            name = "ix_inbox_aggregate",
            columnList = "aggregate_type, aggregate_id, created_at"
        )
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InboxMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "consumer_name", nullable = false, length = 100)
    private String consumerName;

    @Column(name = "event_id", nullable = false, length = 40)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "aggregate_type", nullable = false, length = 40)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 40)
    private String aggregateId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private LocalDateTime processedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public InboxMessage(
        String consumerName,
        String eventId,
        String eventType,
        String aggregateType,
        String aggregateId
    ) {
        this.consumerName = consumerName;
        this.eventId = eventId;
        this.eventType = eventType;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        this.processedAt = now;
        this.createdAt = now;
    }
}