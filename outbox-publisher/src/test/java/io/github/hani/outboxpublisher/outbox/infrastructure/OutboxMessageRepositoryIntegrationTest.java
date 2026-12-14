package io.github.hani.outboxpublisher.outbox.infrastructure;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(
    replace = AutoConfigureTestDatabase.Replace.NONE
)
class OutboxMessageRepositoryIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL =
        new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("outbox_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add(
            "spring.datasource.driver-class-name",
            () -> "com.mysql.cj.jdbc.Driver"
        );
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private OutboxMessageRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM outbox_messages");
    }

    private void insert(
        String aggregateId,
        long sequence,
        String status
    ) {
        jdbcTemplate.update("""
            INSERT INTO outbox_messages (
                event_id,
                deduplication_key,
                event_type,
                aggregate_type,
                aggregate_id,
                aggregate_sequence,
                payload,
                status
            )
            VALUES (?, ?, ?, ?, ?, ?, JSON_OBJECT(), ?)
            """,
            "event-" + aggregateId + "-" + sequence,
            "dedup-" + aggregateId + "-" + sequence,
            "PAYMENT_EVENT",
            "PAYMENT",
            aggregateId,
            sequence,
            status
        );
    }

    private List<Long> findSequences() {
        return repository.findClaimableMessages(10)
            .stream()
            .map(message -> message.getAggregateSequence())
            .toList();
    }
}
