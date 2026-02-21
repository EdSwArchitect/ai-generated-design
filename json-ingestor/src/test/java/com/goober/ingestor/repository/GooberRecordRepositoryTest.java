package com.goober.ingestor.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class GooberRecordRepositoryTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("goober_test")
            .withUsername("goober")
            .withPassword("goober_secret");

    private GooberRecordRepository repository;

    @BeforeEach
    void setUp() {
        DataSource ds = createDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        try (var c = ds.getConnection(); var s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS goober_records (
                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                    data JSONB NOT NULL,
                    source_topic TEXT,
                    source_partition INTEGER,
                    source_offset BIGINT,
                    created_at TIMESTAMPTZ DEFAULT NOW(),
                    updated_at TIMESTAMPTZ DEFAULT NOW()
                )
                """);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        repository = new GooberRecordRepository(ds);
    }

    @Test
    void insert_persistsRecord() {
        Map<String, Object> payload = Map.of("event", "test", "value", 42);
        repository.insert(payload, "json-ingest-test", 0, 0L);

        try (var c = createDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).getConnection();
             var ps = c.prepareStatement("SELECT COUNT(*) FROM goober_records");
             var rs = ps.executeQuery()) {
            rs.next();
            assertThat(rs.getLong(1)).isGreaterThanOrEqualTo(1);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void insertWithReturnId_returnsUuid() {
        var payload = Map.<String, Object>of("key", "value");
        UUID id = repository.insertWithReturnId(payload, "topic", 0, 0L);
        assertThat(id).isNotNull();
    }

    private DataSource createDataSource(String url, String user, String pass) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(url);
        hc.setUsername(user);
        hc.setPassword(pass);
        return new HikariDataSource(hc);
    }
}
