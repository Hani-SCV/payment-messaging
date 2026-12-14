package io.github.hani.outboxpublisher.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mysql.MySQLContainer;

public abstract class AbstractMySqlIntegrationTest {

    static final MySQLContainer MYSQL =
        new MySQLContainer("mysql:8.4")
            .withDatabaseName("outbox_test")
            .withUsername("test")
            .withPassword("test")
            .withInitScript("001_schema.sql");

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    protected static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add(
            "spring.datasource.driver-class-name",
            () -> "com.mysql.cj.jdbc.Driver"
        );
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }
}