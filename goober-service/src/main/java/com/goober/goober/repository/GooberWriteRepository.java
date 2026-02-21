package com.goober.goober.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.util.Map;
import java.util.UUID;

public class GooberWriteRepository {

    private static final Logger log = LoggerFactory.getLogger(GooberWriteRepository.class);

    private final DataSource ds;
    private final ObjectMapper mapper = new ObjectMapper();

    public GooberWriteRepository(DataSource ds) {
        this.ds = ds;
    }

    public Map<String, Object> insert(Map<String, Object> data) {
        try {
            String json = mapper.writeValueAsString(data);
            String sql = "INSERT INTO goober_records (data) VALUES (?::jsonb) RETURNING id, data, created_at, updated_at";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setString(1, json);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return parseRow(rs);
                }
            }
        } catch (Exception e) {
            log.error("Failed to insert", e);
            throw new RuntimeException("Failed to insert", e);
        }
        throw new IllegalStateException("No row returned");
    }

    public Map<String, Object> update(UUID id, Map<String, Object> data) {
        try {
            String json = mapper.writeValueAsString(data);
            String sql = "UPDATE goober_records SET data = ?::jsonb, updated_at = NOW() WHERE id = ? AND deleted_at IS NULL RETURNING id, data, created_at, updated_at";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setString(1, json);
                ps.setObject(2, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return parseRow(rs);
                }
            }
        } catch (Exception e) {
            log.error("Failed to update id={}", id, e);
            throw new RuntimeException("Failed to update", e);
        }
        return null;
    }

    public Map<String, Object> patch(UUID id, Map<String, Object> patch) {
        try {
            String sel = "SELECT data::text FROM goober_records WHERE id = ? AND deleted_at IS NULL";
            String existingJson;
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sel)) {
                ps.setObject(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    existingJson = rs.getString(1);
                }
            }
            Map<String, Object> merged = mapper.readValue(existingJson, new TypeReference<>() {});
            merged.putAll(patch);
            String json = mapper.writeValueAsString(merged);
            String sql = "UPDATE goober_records SET data = ?::jsonb, updated_at = NOW() WHERE id = ? AND deleted_at IS NULL RETURNING id, data, created_at, updated_at";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setString(1, json);
                ps.setObject(2, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return parseRow(rs);
                }
            }
        } catch (Exception e) {
            log.error("Failed to patch id={}", id, e);
            throw new RuntimeException("Failed to patch", e);
        }
        return null;
    }

    public Map<String, Object> markForDeletion(UUID id) {
        try {
            String sql = "UPDATE goober_records SET deleted_at = NOW() WHERE id = ? AND deleted_at IS NULL RETURNING id, data, created_at, updated_at, deleted_at";
            try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
                ps.setObject(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return parseRowWithDeleted(rs);
                }
            }
        } catch (Exception e) {
            log.error("Failed to markForDeletion id={}", id, e);
            throw new RuntimeException("Failed to mark for deletion", e);
        }
        return null;
    }

    private Map<String, Object> parseRowWithDeleted(ResultSet rs) throws Exception {
        String dataJson = rs.getString("data");
        Map<String, Object> data = dataJson != null ? mapper.readValue(dataJson, new TypeReference<>() {}) : Map.of();
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("id", rs.getObject("id", UUID.class));
        m.put("data", data);
        m.put("created_at", rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null);
        m.put("updated_at", rs.getTimestamp("updated_at") != null ? rs.getTimestamp("updated_at").toInstant() : null);
        m.put("deleted_at", rs.getTimestamp("deleted_at") != null ? rs.getTimestamp("deleted_at").toInstant() : null);
        return m;
    }

    private Map<String, Object> parseRow(ResultSet rs) throws Exception {
        String dataJson = rs.getString("data");
        Map<String, Object> data = dataJson != null ? mapper.readValue(dataJson, new TypeReference<>() {}) : Map.of();
        return Map.of(
                "id", rs.getObject("id", UUID.class),
                "data", (Object) data,
                "created_at", rs.getTimestamp("created_at").toInstant(),
                "updated_at", rs.getTimestamp("updated_at").toInstant()
        );
    }
}
