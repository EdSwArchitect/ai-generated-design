package com.goober.ingestor.schema;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

public class DatabaseSchemaInitializer {

    public static void init(DataSource ds) {
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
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
            s.execute("CREATE INDEX IF NOT EXISTS idx_goober_records_created_at ON goober_records(created_at DESC)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_goober_records_data ON goober_records USING GIN (data)");
        } catch (Exception e) {
            throw new RuntimeException("Failed to init schema", e);
        }
    }
}
