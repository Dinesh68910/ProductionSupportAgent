package com.learning.supportagent;

import java.io.IOException;

import javax.sql.DataSource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Gives tests a real but temporary PostgreSQL, so the support_agent database is never touched. */
@TestConfiguration
public class TestDatabase {

    /** Starts an empty PostgreSQL on a free port. Spring closes it when the tests end. */
    @Bean(destroyMethod = "close")
    EmbeddedPostgres temporaryPostgres() throws IOException {
        return EmbeddedPostgres.start();
    }

    /** Replaces the connection from application.yml. Flyway then creates the tables in it. */
    @Bean
    DataSource dataSource(EmbeddedPostgres temporaryPostgres) {
        return temporaryPostgres.getPostgresDatabase();
    }
}
