package com.goober.ingestor.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

public class GooberRecordRepository {

    private static final Logger log = LoggerFactory.getLogger(GooberRecordRepository.class);

    private final DataSource ds;
    private final ObjectMapper mapper = new ObjectMapper();

    public GooberRecordRepository(DataSource ds) {
        this.ds = ds;
    }

    public void insert(Object data, String sourceTopic, Integer sourcePartition, Long sourceOffset) {
        try {
            String json = mapper.writeValueAsString(data);
            String sql = "INSERT INTO goober_records (data, source_topic, source_partition, source_offset) VALUES (?::jsonb, ?, ?, ?)";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setString(1, json);
                ps.setString(2, sourceTopic);
                ps.setObject(3, sourcePartition);
                ps.setObject(4, sourceOffset);
                ps.executeUpdate();
            }
        } catch (Exception e) {
            log.error("Failed to insert from {}:{}", sourceTopic, sourceOffset, e);
            throw new RuntimeException("Failed to insert", e);
        }
    }

    public UUID insertWithReturnId(Object data, String sourceTopic, Integer sourcePartition, Long sourceOffset) {
        try {
            String json = mapper.writeValueAsString(data);
            String sql = "INSERT INTO goober_records (data, source_topic, source_partition, source_offset) VALUES (?::jsonb, ?, ?, ?) RETURNING id";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setString(1, json);
                ps.setString(2, sourceTopic);
                ps.setObject(3, sourcePartition);
                ps.setObject(4, sourceOffset);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getObject("id", UUID.class);
                }
            }
        } catch (Exception e) {
            log.error("Failed to insertWithReturnId from {}:{}", sourceTopic, sourceOffset, e);
            throw new RuntimeException("Failed to insert", e);
        }
        throw new IllegalStateException("No id returned");
    }
}
