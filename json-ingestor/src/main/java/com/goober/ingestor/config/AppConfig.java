package com.goober.ingestor.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.eclipse.microprofile.config.ConfigProvider;

import javax.sql.DataSource;

public class AppConfig {

    private final String kafkaBootstrapServers;
    private final String kafkaTopic;
    private final String kafkaGroupId;
    private final String kafkaSecurityProtocol;
    private final String kafkaSaslUsername;
    private final String kafkaSaslPassword;
    private final String kafkaSslTruststoreLocation;
    private final String kafkaSslTruststorePassword;
    private final boolean kafkaEnabled;
    private final String datasourceUrl;
    private final String datasourceUsername;
    private final String datasourcePassword;
    private final boolean metricsEnabled;
    private final int metricsPort;

    public AppConfig(
            String kafkaBootstrapServers,
            String kafkaTopic,
            String kafkaGroupId,
            String kafkaSecurityProtocol,
            String kafkaSaslUsername,
            String kafkaSaslPassword,
            String kafkaSslTruststoreLocation,
            String kafkaSslTruststorePassword,
            boolean kafkaEnabled,
            String datasourceUrl,
            String datasourceUsername,
            String datasourcePassword,
            boolean metricsEnabled,
            int metricsPort) {
        this.kafkaBootstrapServers = kafkaBootstrapServers;
        this.kafkaTopic = kafkaTopic;
        this.kafkaGroupId = kafkaGroupId;
        this.kafkaSecurityProtocol = kafkaSecurityProtocol;
        this.kafkaSaslUsername = kafkaSaslUsername;
        this.kafkaSaslPassword = kafkaSaslPassword;
        this.kafkaSslTruststoreLocation = kafkaSslTruststoreLocation;
        this.kafkaSslTruststorePassword = kafkaSslTruststorePassword;
        this.kafkaEnabled = kafkaEnabled;
        this.datasourceUrl = datasourceUrl;
        this.datasourceUsername = datasourceUsername;
        this.datasourcePassword = datasourcePassword;
        this.metricsEnabled = metricsEnabled;
        this.metricsPort = metricsPort;
    }

    public static AppConfig fromEnv() {
        var config = ConfigProvider.getConfig();
        return new AppConfig(
                config.getValue("app.kafka.bootstrap-servers", String.class),
                config.getValue("app.kafka.topic", String.class),
                config.getValue("app.kafka.group-id", String.class),
                config.getOptionalValue("app.kafka.security-protocol", String.class).orElse("SASL_PLAINTEXT"),
                config.getOptionalValue("app.kafka.sasl.username", String.class).orElse("ingestor"),
                config.getOptionalValue("app.kafka.sasl.password", String.class).orElse("ingestor-secret"),
                config.getOptionalValue("app.kafka.ssl.truststore.location", String.class).orElse(null),
                config.getOptionalValue("app.kafka.ssl.truststore.password", String.class).orElse(null),
                config.getOptionalValue("app.kafka.enabled", Boolean.class).orElse(true),
                config.getOptionalValue("app.datasource.url", String.class).orElse("jdbc:postgresql://localhost:5432/goober"),
                config.getOptionalValue("app.datasource.username", String.class).orElse("goober"),
                config.getOptionalValue("app.datasource.password", String.class).orElse("goober_secret"),
                config.getOptionalValue("app.metrics.enabled", Boolean.class).orElse(true),
                config.getOptionalValue("app.http.port", Integer.class).orElse(9091)
        );
    }

    public DataSource createDataSource() {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(datasourceUrl);
        hc.setUsername(datasourceUsername);
        hc.setPassword(datasourcePassword);
        hc.setDriverClassName("org.postgresql.Driver");
        return new HikariDataSource(hc);
    }

    public String getKafkaBootstrapServers() { return kafkaBootstrapServers; }
    public String getKafkaTopic() { return kafkaTopic; }
    public String getKafkaGroupId() { return kafkaGroupId; }
    public String getKafkaSecurityProtocol() { return kafkaSecurityProtocol; }
    public String getKafkaSaslUsername() { return kafkaSaslUsername; }
    public String getKafkaSaslPassword() { return kafkaSaslPassword; }
    public String getKafkaSslTruststoreLocation() { return kafkaSslTruststoreLocation; }
    public String getKafkaSslTruststorePassword() { return kafkaSslTruststorePassword; }
    public boolean isKafkaEnabled() { return kafkaEnabled; }
    public boolean isMetricsEnabled() { return metricsEnabled; }
    public int getMetricsPort() { return metricsPort; }
}
