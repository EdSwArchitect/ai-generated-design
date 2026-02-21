package com.goober.ingestor;

import com.goober.ingestor.config.AppConfig;
import com.goober.ingestor.consumer.JsonIngestConsumer;
import com.goober.ingestor.metrics.MetricsServer;
import com.goober.ingestor.repository.GooberRecordRepository;
import com.goober.ingestor.schema.DatabaseSchemaInitializer;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.util.concurrent.CountDownLatch;

public class JsonIngestorMain {

    private static final Logger log = LoggerFactory.getLogger(JsonIngestorMain.class);

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.fromEnv();
        DataSource ds = config.createDataSource();
        DatabaseSchemaInitializer.init(ds);

        GooberRecordRepository repository = new GooberRecordRepository(ds);

        PrometheusMeterRegistry meterRegistry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        MetricsServer metricsServer = null;
        if (config.isMetricsEnabled()) {
            metricsServer = new MetricsServer(config.getMetricsPort(), meterRegistry);
            metricsServer.start();
        }

        JsonIngestConsumer consumer = new JsonIngestConsumer(config, repository, meterRegistry);
        consumer.start();

        log.info("JSON Ingestor started, consuming from topic {}", config.getKafkaTopic());

        CountDownLatch latch = new CountDownLatch(1);
        final MetricsServer serverToStop = metricsServer;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down...");
            consumer.stop();
            if (serverToStop != null) {
                serverToStop.stop();
            }
            latch.countDown();
        }));
        latch.await();
    }
}
