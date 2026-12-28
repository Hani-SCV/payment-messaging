package io.github.hani.paymentconsumer.notification.application;

import io.github.hani.paymentconsumer.kafka.PaymentCompletedPayload;
import io.github.hani.paymentconsumer.kafka.PaymentEventEnvelope;
import io.github.hani.paymentconsumer.notification.domain.PaymentNotification;
import io.github.hani.paymentconsumer.notification.infrastructure.PaymentNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentNotificationService {

    private final PaymentNotificationRepository repository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(PaymentEventEnvelope event, PaymentCompletedPayload payload) {
        repository.save(new PaymentNotification(event, payload));
    }
}
