package io.github.hani.paymentconsumer.notification.infrastructure;

import io.github.hani.paymentconsumer.notification.domain.PaymentNotification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentNotificationRepository extends JpaRepository<PaymentNotification, Long> {
}
