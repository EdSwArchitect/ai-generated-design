package com.goober.goober.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.eclipse.microprofile.config.ConfigProvider;

import javax.sql.DataSource;

public class AppConfig {

    private final int httpPort;
    private final String readDsUrl;
    private final String writeDsUrl;
    private final String username;
    private final String password;
    private final boolean metricsEnabled;
    private final int metricsPort;

    public AppConfig(int httpPort, String readDsUrl, String writeDsUrl, String username, String password, boolean metricsEnabled, int metricsPort) {
        this.httpPort = httpPort;
        this.readDsUrl = readDsUrl;
        this.writeDsUrl = writeDsUrl;
        this.username = username;
        this.password = password;
        this.metricsEnabled = metricsEnabled;
        this.metricsPort = metricsPort;
    }

    public static AppConfig fromEnv() {
        var config = ConfigProvider.getConfig();
        // Support both goober.read-datasource.url (properties) and goober.read.datasource.url (env vars)
        String readUrl = config.getOptionalValue("goober.read-datasource.url", String.class)
                .or(() -> config.getOptionalValue("goober.read.datasource.url", String.class))
                .orElse("jdbc:postgresql://localhost:5432/goober");
        String writeUrl = config.getOptionalValue("goober.write-datasource.url", String.class)
                .or(() -> config.getOptionalValue("goober.write.datasource.url", String.class))
                .orElse(readUrl);

        return new AppConfig(
                config.getOptionalValue("goober.http.port", Integer.class).orElse(8080),
                readUrl,
                writeUrl,
                config.getOptionalValue("goober.datasource.username", String.class).orElse("goober"),
                config.getOptionalValue("goober.datasource.password", String.class).orElse("goober_secret"),
                config.getOptionalValue("app.metrics.enabled", Boolean.class).orElse(true),
                config.getOptionalValue("app.metrics.port", Integer.class).orElse(9090)
        );
    }

    public DataSource createReadDataSource() {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(readDsUrl);
        hc.setUsername(username);
        hc.setPassword(password);
        hc.setDriverClassName("org.postgresql.Driver");
        return new HikariDataSource(hc);
    }

    public DataSource createWriteDataSource() {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(writeDsUrl);
        hc.setUsername(username);
        hc.setPassword(password);
        hc.setDriverClassName("org.postgresql.Driver");
        return new HikariDataSource(hc);
    }

    public int getHttpPort() { return httpPort; }
    public int getMetricsPort() { return metricsPort; }
    public boolean isMetricsEnabled() { return metricsEnabled; }
}
