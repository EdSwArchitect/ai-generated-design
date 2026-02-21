package com.goober.ingestor.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goober.ingestor.config.AppConfig;
import com.goober.ingestor.repository.GooberRecordRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class JsonIngestConsumer {

    private static final Logger log = LoggerFactory.getLogger(JsonIngestConsumer.class);
    private final AppConfig config;
    private final GooberRecordRepository repository;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private KafkaConsumer<String, String> consumer;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Counter ingestedCounter;
    private final Counter errorCounter;

    public JsonIngestConsumer(AppConfig config, GooberRecordRepository repository, MeterRegistry meterRegistry) {
        this.config = config;
        this.repository = repository;
        this.ingestedCounter = Counter.builder("json_ingestor_records_ingested_total")
                .description("Total records ingested from Kafka")
                .register(meterRegistry);
        this.errorCounter = Counter.builder("json_ingestor_errors_total")
                .description("Total ingest errors")
                .register(meterRegistry);
    }

    public void start() {
        if (!config.isKafkaEnabled()) {
            log.info("Kafka disabled, not starting consumer");
            return;
        }
        String jaasConfig = String.format(
                "org.apache.kafka.common.security.plain.PlainLoginModule required username=\"%s\" password=\"%s\";",
                config.getKafkaSaslUsername(), config.getKafkaSaslPassword());

        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, config.getKafkaBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, config.getKafkaGroupId());
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put("security.protocol", config.getKafkaSecurityProtocol());
        props.put("sasl.mechanism", "PLAIN");
        props.put("sasl.jaas.config", jaasConfig);

        if ("SASL_SSL".equals(config.getKafkaSecurityProtocol())) {
            String truststoreLocation = config.getKafkaSslTruststoreLocation();
            if (truststoreLocation == null || truststoreLocation.isBlank()) {
                throw new IllegalStateException("app.kafka.ssl.truststore.location is required when security-protocol is SASL_SSL");
            }
            props.put("ssl.truststore.location", truststoreLocation);
            if (config.getKafkaSslTruststorePassword() != null && !config.getKafkaSslTruststorePassword().isBlank()) {
                props.put("ssl.truststore.password", config.getKafkaSslTruststorePassword());
            }
        }

        consumer = new KafkaConsumer<>(props);
        consumer.subscribe(Collections.singletonList(config.getKafkaTopic()));

        new Thread(this::pollLoop, "kafka-consumer").start();
    }

    private void pollLoop() {
        while (running.get() && consumer != null) {
            try {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(1000));
                for (ConsumerRecord<String, String> record : records) {
                    try {
                        Object payload = objectMapper.readValue(record.value(), Object.class);
                        repository.insert(payload, record.topic(), record.partition(), record.offset());
                        ingestedCounter.increment();
                        log.info("Ingested record from {}:{}", record.topic(), record.offset());
                    } catch (Exception e) {
                        errorCounter.increment();
                        log.error("Ingest failed: {}", e.getMessage());
                    }
                }
            } catch (Exception e) {
                if (running.get()) log.error("Poll error: {}", e.getMessage());
            }
        }
    }

    public void stop() {
        running.set(false);
        if (consumer != null) {
            consumer.wakeup();
            consumer.close();
        }
    }
}
