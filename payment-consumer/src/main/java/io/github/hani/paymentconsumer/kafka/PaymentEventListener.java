package io.github.hani.paymentconsumer.kafka;

import io.github.hani.paymentconsumer.inbox.application.InboxService;
import io.github.hani.paymentconsumer.notification.application.PaymentNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    public static final String CONSUMER_NAME = "payment-notification";

    private final PaymentEventDeserializer deserializer;
    private final InboxService inboxService;
    private final PaymentNotificationService notificationService;

    @KafkaListener(topics = "${payment.consumer.topic:payment-events}")
    public void onMessage(@Payload(required = false) String value) {
        var event = deserializer.deserialize(value);

        boolean processed = inboxService.process(
            CONSUMER_NAME,
            event.eventId(),
            event.eventType(),
            event.aggregateType(),
            event.aggregateId(),
            () -> notificationService.record(event, event.payload())
        );

        log.info("결제 이벤트 수신. eventId={}, processed={}", event.eventId(), processed);
    }
}
