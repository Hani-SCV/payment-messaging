package io.github.hani.paymentconsumer.inbox.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=create",
    "spring.kafka.listener.auto-startup=false"
})
class InboxServiceIntegrationTest {

    @Container
    static final MySQLContainer mysql =
        new MySQLContainer("mysql:8.4")
            .withDatabaseName("consumer_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private InboxService inboxService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS consumer_test_results (
                id BIGINT NOT NULL AUTO_INCREMENT,
                event_id VARCHAR(40) NOT NULL,
                PRIMARY KEY (id)
            ) ENGINE=InnoDB
            """);

        jdbcTemplate.execute("DELETE FROM consumer_test_results");
    }

    @Test
    void 동일한_이벤트는_한번만_처리한다() {
        // given
        String consumerName = "payment-consumer";
        String eventId = "event-001";

        // when
        boolean firstResult = inboxService.process(
            consumerName,
            eventId,
            "PAYMENT_APPROVED",
            "PAYMENT",
            "payment-001",
            () -> jdbcTemplate.update(
                "INSERT INTO consumer_test_results (event_id) VALUES (?)",
                eventId
            )
        );

        boolean secondResult = inboxService.process(
            consumerName,
            eventId,
            "PAYMENT_APPROVED",
            "PAYMENT",
            "payment-001",
            () -> jdbcTemplate.update(
                "INSERT INTO consumer_test_results (event_id) VALUES (?)",
                eventId
            )
        );

        // then
        assertTrue(firstResult);
        assertFalse(secondResult);

        assertEquals(
            1,
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inbox_messages WHERE consumer_name = ? AND event_id = ?",
                Integer.class,
                consumerName,
                eventId
            )
        );

        assertEquals(
            1,
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM consumer_test_results WHERE event_id = ?",
                Integer.class,
                eventId
            )
        );
    }

    @Test
    void 비즈니스_처리에_실패하면_Inbox도_롤백한다() {
        // given
        String consumerName = "payment-consumer";
        String eventId = "event-002";

        // when
        assertThrows(
            RuntimeException.class,
            () -> inboxService.process(
                consumerName,
                eventId,
                "PAYMENT_APPROVED",
                "PAYMENT",
                "payment-002",
                () -> {
                    jdbcTemplate.update(
                        "INSERT INTO consumer_test_results (event_id) VALUES (?)",
                        eventId
                    );

                    throw new RuntimeException("Business processing failed");
                }
            )
        );

        // then
        assertEquals(
            0,
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inbox_messages WHERE consumer_name = ? AND event_id = ?",
                Integer.class,
                consumerName,
                eventId
            )
        );

        assertEquals(
            0,
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM consumer_test_results WHERE event_id = ?",
                Integer.class,
                eventId
            )
        );
    }
}