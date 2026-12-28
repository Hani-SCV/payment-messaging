package io.github.hani.paymentconsumer.kafka;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@DirtiesContext
@EmbeddedKafka(
    partitions = 1,
    topics = {"payment-events", "payment-events.DLT"},
    bootstrapServersProperty = "spring.kafka.bootstrap-servers",
    brokerProperties = {"offsets.topic.num.partitions=1", "group.initial.rebalance.delay.ms=0"}
)
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=create",
    "spring.kafka.consumer.group-id=payment-listener-integration"
})
class PaymentEventListenerIntegrationTest {

    @Container
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4")
        .withDatabaseName("consumer_test")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    KafkaTemplate<Object, Object> kafkaTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM payment_notifications");
        jdbc.update("DELETE FROM inbox_messages");
    }

    @Test
    void Kafka_수신과_중복_방지를_검증한다() throws Exception {
        String event = PaymentEventDeserializerTest.EVENT;
        String next = event.replace("event-001", "event-002")
            .replace("payment-001", "payment-002");

        kafkaTemplate.send("payment-events", "payment-001", event).get(10, TimeUnit.SECONDS);
        kafkaTemplate.send("payment-events", "payment-001", event).get(10, TimeUnit.SECONDS);
        kafkaTemplate.send("payment-events", "payment-002", next).get(10, TimeUnit.SECONDS);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM inbox_messages", Integer.class));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payment_notifications", Integer.class));
            assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_notifications WHERE event_id = ? AND amount = 88.80 AND currency = 'CNY'",
                Integer.class, "event-001"
            ));
        });
    }

    @Test
    void 잘못된_메시지는_Inbox에_저장하지_않고_DLT로_보낸다() throws Exception {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of("payment-events.DLT"));
            kafkaTemplate.send("payment-events", "invalid", "{").get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertTrue(java.util.stream.StreamSupport.stream(
                    consumer.poll(Duration.ofSeconds(1)).spliterator(), false
                ).anyMatch(record -> "{".equals(record.value())))
            );
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inbox_messages", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payment_notifications", Integer.class));
    }
}
