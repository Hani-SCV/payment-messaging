
package io.github.hani.outboxpublisher.outbox.scheduler;

import io.github.hani.outboxpublisher.outbox.application.OutboxPublishService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    @Mock
    private OutboxPublishService outboxPublishService;

    private OutboxPublisherScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new OutboxPublisherScheduler(outboxPublishService);
    }

    @Test
    void publish를_호출하면_PublishService를_실행한다() {
        scheduler.publish();

        verify(outboxPublishService).publishBatch();
    }

    @Test
    void PublishService에서_예외가_발생해도_예외를_전파하지_않는다() {
        doThrow(new RuntimeException("publish failed"))
            .when(outboxPublishService)
            .publishBatch();

        assertDoesNotThrow(() -> scheduler.publish());

        verify(outboxPublishService).publishBatch();
    }
}
