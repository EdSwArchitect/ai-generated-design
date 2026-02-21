package com.goober.goober.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GooberReadRepository {

    private static final Logger log = LoggerFactory.getLogger(GooberReadRepository.class);

    private final DataSource ds;
    private final ObjectMapper mapper = new ObjectMapper();

    public GooberReadRepository(DataSource ds) {
        this.ds = ds;
    }

    public List<Map<String, Object>> list(int limit, int offset, String searchQuery, boolean includeDeleted) {
        StringBuilder sql = new StringBuilder(
            "SELECT id, data, created_at, updated_at, deleted_at FROM goober_records WHERE 1=1 ");
        if (!includeDeleted) {
            sql.append("AND deleted_at IS NULL ");
        }
        if (searchQuery != null && !searchQuery.isBlank()) {
            sql.append("AND data::text ILIKE ? ");
        }
        sql.append("ORDER BY created_at DESC LIMIT ? OFFSET ?");

        try (var c = ds.getConnection(); var ps = c.prepareStatement(sql.toString())) {
            int idx = 1;
            if (searchQuery != null && !searchQuery.isBlank()) {
                ps.setString(idx++, "%" + searchQuery.replace("%", "\\%").replace("_", "\\_") + "%");
            }
            ps.setInt(idx++, limit);
            ps.setInt(idx, offset);
            var rows = new ArrayList<Map<String, Object>>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapRow(rs));
                }
            }
            return rows;
        } catch (Exception e) {
            log.error("Failed to list limit={} offset={}", limit, offset, e);
            throw new RuntimeException("Failed to list", e);
        }
    }

    public Map<String, Object> getById(UUID id, boolean includeDeleted) {
        String sql = "SELECT id, data, source_topic, source_partition, source_offset, created_at, updated_at, deleted_at FROM goober_records WHERE id = ?";
        if (!includeDeleted) {
            sql = "SELECT id, data, source_topic, source_partition, source_offset, created_at, updated_at, deleted_at FROM goober_records WHERE id = ? AND deleted_at IS NULL";
        }
        try (var c = ds.getConnection(); var ps = c.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRowFull(rs);
                }
            }
        } catch (Exception e) {
            log.error("Failed to getById id={}", id, e);
            throw new RuntimeException("Failed to getById", e);
        }
        return null;
    }

    private Map<String, Object> mapRow(ResultSet rs) throws Exception {
        String dataJson = rs.getString("data");
        Map<String, Object> data = dataJson != null ? mapper.readValue(dataJson, new TypeReference<>() {}) : Map.of();
        Map<String, Object> m = new HashMap<>();
        m.put("id", rs.getObject("id", UUID.class));
        m.put("data", data);
        m.put("created_at", toInstant(rs.getTimestamp("created_at")));
        m.put("updated_at", toInstant(rs.getTimestamp("updated_at")));
        m.put("deleted_at", toInstant(rs.getTimestamp("deleted_at")));
        return m;
    }

    private Map<String, Object> mapRowFull(ResultSet rs) throws Exception {
        String dataJson = rs.getString("data");
        Map<String, Object> data = dataJson != null ? mapper.readValue(dataJson, new TypeReference<>() {}) : Map.of();
        Map<String, Object> m = new HashMap<>();
        m.put("id", rs.getObject("id", UUID.class));
        m.put("data", data);
        m.put("source_topic", rs.getString("source_topic"));
        m.put("source_partition", rs.getObject("source_partition", Integer.class));
        m.put("source_offset", rs.getObject("source_offset", Long.class));
        m.put("created_at", toInstant(rs.getTimestamp("created_at")));
        m.put("updated_at", toInstant(rs.getTimestamp("updated_at")));
        m.put("deleted_at", toInstant(rs.getTimestamp("deleted_at")));
        return m;
    }

    private static Object toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
