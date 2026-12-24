package io.github.hani.paymentconsumer.inbox.application;

import io.github.hani.paymentconsumer.inbox.domain.InboxMessage;
import io.github.hani.paymentconsumer.inbox.infrastructure.InboxMessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InboxServiceTest {

    @Mock
    private InboxMessageRepository inboxMessageRepository;

    @InjectMocks
    private InboxService inboxService;

    @Test
    void 이미_처리한_이벤트는_비즈니스_로직을_실행하지_않는다() {
        // given
        when(inboxMessageRepository.existsByConsumerNameAndEventId(
            "payment-consumer",
            "event-001"
        )).thenReturn(true);

        Runnable handler = mock(Runnable.class);

        // when
        boolean result = inboxService.process(
            "payment-consumer",
            "event-001",
            "PAYMENT_APPROVED",
            "PAYMENT",
            "payment-001",
            handler
        );

        // then
        assertFalse(result);

        verify(inboxMessageRepository, never()).saveAndFlush(any());
        verify(handler, never()).run();
    }

    @Test
    void 처음_수신한_이벤트는_Inbox_저장_후_비즈니스_로직을_실행한다() {
        // given
        when(inboxMessageRepository.existsByConsumerNameAndEventId(
            "payment-consumer",
            "event-001"
        )).thenReturn(false);

        Runnable handler = mock(Runnable.class);

        // when
        boolean result = inboxService.process(
            "payment-consumer",
            "event-001",
            "PAYMENT_APPROVED",
            "PAYMENT",
            "payment-001",
            handler
        );

        // then
        assertTrue(result);

        InOrder inOrder = inOrder(inboxMessageRepository, handler);

        inOrder.verify(inboxMessageRepository)
            .saveAndFlush(any(InboxMessage.class));

        inOrder.verify(handler).run();
    }

    @Test
    void Inbox_저장에_실패하면_비즈니스_로직을_실행하지_않는다() {
        // given
        when(inboxMessageRepository.existsByConsumerNameAndEventId(
            "payment-consumer",
            "event-001"
        )).thenReturn(false);

        doThrow(new RuntimeException("DB insert failed"))
            .when(inboxMessageRepository)
            .saveAndFlush(any(InboxMessage.class));

        Runnable handler = mock(Runnable.class);

        // when & then
        org.junit.jupiter.api.Assertions.assertThrows(
            RuntimeException.class,
            () -> inboxService.process(
                "payment-consumer",
                "event-001",
                "PAYMENT_APPROVED",
                "PAYMENT",
                "payment-001",
                handler
            )
        );

        verify(handler, never()).run();
    }
}