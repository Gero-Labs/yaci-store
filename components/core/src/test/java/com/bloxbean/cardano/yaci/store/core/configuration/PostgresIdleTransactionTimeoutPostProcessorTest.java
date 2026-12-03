package com.bloxbean.cardano.yaci.store.core.configuration;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PostgresIdleTransactionTimeoutPostProcessorTest {

    @Test
    void setsTheTimeoutOnPostgresPools() {
        HikariDataSource dataSource = hikari("jdbc:postgresql://localhost:5432/yaci_store");

        new PostgresIdleTransactionTimeoutPostProcessor(1800).postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(dataSource.getConnectionInitSql()).isEqualTo("SET idle_in_transaction_session_timeout = '1800s'");
    }

    @Test
    void leavesOtherDatabasesAlone() {
        HikariDataSource h2 = hikari("jdbc:h2:mem:test");
        HikariDataSource duckdb = hikari("jdbc:duckdb:/tmp/analytics.duckdb");

        var postProcessor = new PostgresIdleTransactionTimeoutPostProcessor(1800);
        postProcessor.postProcessBeforeInitialization(h2, "dataSource");
        postProcessor.postProcessBeforeInitialization(duckdb, "duckDbWriterDataSource");

        assertThat(h2.getConnectionInitSql()).isNull();
        assertThat(duckdb.getConnectionInitSql()).isNull();
    }

    @Test
    void keepsAConfiguredConnectionInitSql() {
        HikariDataSource dataSource = hikari("jdbc:postgresql://localhost:5432/yaci_store");
        dataSource.setConnectionInitSql("SET search_path = preview");

        new PostgresIdleTransactionTimeoutPostProcessor(1800).postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(dataSource.getConnectionInitSql()).isEqualTo("SET search_path = preview");
    }

    @Test
    void zeroTurnsItOff() {
        HikariDataSource dataSource = hikari("jdbc:postgresql://localhost:5432/yaci_store");

        new PostgresIdleTransactionTimeoutPostProcessor(0).postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(dataSource.getConnectionInitSql()).isNull();
    }

    /**
     * DatabaseStartupWait opens a connection in postProcessAfterInitialization, which starts the pool and seals its
     * configuration. The timeout must already be set by then, whatever order the post processors run in.
     */
    @Test
    void isSetBeforeAnyPostProcessorCanStartThePool() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            assertThat(Config.seenAfterInitialization.get()).isEqualTo("SET idle_in_transaction_session_timeout = '1800s'");
        }
    }

    @Configuration
    static class Config {
        static final AtomicReference<String> seenAfterInitialization = new AtomicReference<>();

        @Bean
        static BeanPostProcessor startsThePool() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof HikariDataSource dataSource)
                        seenAfterInitialization.set(dataSource.getConnectionInitSql());
                    return bean;
                }
            };
        }

        @Bean
        static PostgresIdleTransactionTimeoutPostProcessor postgresIdleTransactionTimeoutPostProcessor() {
            return new PostgresIdleTransactionTimeoutPostProcessor(1800);
        }

        @Bean
        HikariDataSource dataSource() {
            return hikari("jdbc:postgresql://localhost:5432/yaci_store");
        }
    }

    private static HikariDataSource hikari(String url) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(url);
        return dataSource;
    }
}
