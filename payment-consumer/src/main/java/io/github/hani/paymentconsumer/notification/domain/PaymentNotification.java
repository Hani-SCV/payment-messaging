package io.github.hani.paymentconsumer.notification.domain;

import io.github.hani.paymentconsumer.kafka.PaymentCompletedPayload;
import io.github.hani.paymentconsumer.kafka.PaymentEventEnvelope;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "payment_notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 40)
    private String eventId;

    @Column(name = "payment_id", nullable = false, length = 40)
    private String paymentId;

    @Column(name = "order_id", nullable = false, length = 40)
    private String orderId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public PaymentNotification(PaymentEventEnvelope event, PaymentCompletedPayload payload) {
        this.eventId = event.eventId();
        this.paymentId = payload.paymentId();
        this.orderId = payload.orderId();
        this.amount = payload.amount();
        this.currency = payload.currency();
        this.occurredAt = event.occurredAt();
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
