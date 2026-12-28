package io.github.hani.paymentconsumer.kafka;

import io.github.hani.paymentconsumer.inbox.application.InboxService;
import io.github.hani.paymentconsumer.notification.application.PaymentNotificationService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentEventListenerTest {

    private final InboxService inbox = mock(InboxService.class);
    private final PaymentNotificationService notifications = mock(PaymentNotificationService.class);
    private final PaymentEventListener listener = new PaymentEventListener(
        new PaymentEventDeserializer(JsonMapper.builder().build()), inbox, notifications
    );

    @Test
    void 역직렬화한_메타데이터와_핸들러를_Inbox에_전달한다() {
        when(inbox.process(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
            .thenAnswer(invocation -> {
                invocation.<Runnable>getArgument(5).run();
                return true;
            });

        listener.onMessage(PaymentEventDeserializerTest.EVENT);

        verify(inbox).process(eq(PaymentEventListener.CONSUMER_NAME), eq("event-001"),
            eq("PAYMENT_COMPLETED"), eq("PAYMENT"), eq("payment-001"), any());
        verify(notifications).record(any(PaymentEventEnvelope.class), any(PaymentCompletedPayload.class));
    }

    @Test
    void 중복이면_알림을_기록하지_않는다() {
        when(inbox.process(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
            .thenReturn(false);

        listener.onMessage(PaymentEventDeserializerTest.EVENT);

        verifyNoInteractions(notifications);
    }

    @Test
    void 역직렬화_실패시_Inbox를_호출하지_않는다() {
        assertThrows(InvalidPaymentEventException.class, () -> listener.onMessage("{"));
        verifyNoInteractions(inbox, notifications);
    }

    @Test
    void 처리_실패를_Kafka에_전파한다() {
        when(inbox.process(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
            .thenThrow(new IllegalStateException("DB unavailable"));

        assertThrows(IllegalStateException.class, () -> listener.onMessage(PaymentEventDeserializerTest.EVENT));
    }
}
