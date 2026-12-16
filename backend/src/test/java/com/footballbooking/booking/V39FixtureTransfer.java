package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.postgresql.PGConnection;

/**
 * Only for bounded synthetic fixtures in the paired Testcontainers created by V39UpgradeTests.
 * No URL, file import, runtime bean or command-line entry point. Never copies Flyway history.
 */
final class V39FixtureTransfer {
    private static final List<String> TABLES = List.of(
            "users", "stadiums", "fields", "field_slot_plans", "field_slot_plan_days", "field_slot_templates",
            "field_occupancy_days", "field_slot_occupancies", "bookings", "occupancy_source_generations",
            "booking_cancellation_policy_snapshot_tiers", "booking_status_history", "booking_completion_attempts",
            "payments", "payment_attempts", "payment_provider_events", "online_payment_completions",
            "payment_provider_event_raw_evidence", "stadium_cancellation_policies");

    record Seal(String database, String shape, String history) {}
    record Sequence(long value, boolean called) {}
    record Snapshot(Map<String, String> rows, Map<String, Sequence> sequences) {}

    private V39FixtureTransfer() {}

    static String scalar(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement(); var r = s.executeQuery(sql)) {
            if (!r.next()) throw new SQLException("No result");
            return r.getString(1);
        }
    }

    static String hash(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    // Taken immediately after Flyway, before seeding. Include generated columns, guards and indices.
    static Seal seal(Connection c) throws Exception {
        String shape = scalar(c, """
                SELECT string_agg(item, E'\\n' ORDER BY item) FROM (
                    SELECT to_jsonb(t)::text AS item FROM information_schema.columns t WHERE table_schema='public'
                    UNION ALL SELECT indexdef FROM pg_indexes WHERE schemaname='public'
                    UNION ALL SELECT conrelid::regclass::text || conname || pg_get_constraintdef(oid)
                        FROM pg_constraint WHERE connamespace='public'::regnamespace
                    UNION ALL SELECT tgenabled::text || pg_get_triggerdef(oid) FROM pg_trigger
                        WHERE NOT tgisinternal AND tgrelid IN (SELECT oid FROM pg_class WHERE relnamespace='public'::regnamespace)
                    UNION ALL SELECT pg_get_functiondef(oid) FROM pg_proc
                        WHERE pronamespace='public'::regnamespace AND prokind='f'
                    UNION ALL SELECT (to_jsonb(q) - 'last_value')::text FROM pg_sequences q WHERE schemaname='public'
                ) definitions
                """);
        return new Seal(scalar(c, "SELECT current_database()"), hash(shape), history(c, Integer.MAX_VALUE));
    }

    static String history(Connection c, int through) throws Exception {
        // V30 records the preflight of each particular DB. Like Flyway history, it stays local.
        return hash(scalar(c, """
                SELECT jsonb_build_array(
                    (SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)
                       FROM flyway_schema_history h WHERE installed_rank <= %d),
                    (SELECT jsonb_agg(to_jsonb(p) ORDER BY run_key) FROM legacy_occupancy_preflight_reports p),
                    (SELECT jsonb_agg(to_jsonb(r) ORDER BY run_key) FROM legacy_occupancy_backfill_readiness r)
                )::text
                """.formatted(through)));
    }

    private static String identifier(String value) {
        if (!value.matches("[a-z][a-z0-9_]*")) throw new IllegalArgumentException("Unexpected identifier");
        return value;
    }

    private static Map<String, String> snapshotRows(Connection c) throws Exception {
        Map<String, String> rows = new LinkedHashMap<>();

        try (var s = c.createStatement(); var tables = s.executeQuery("""
                SELECT tablename FROM pg_tables WHERE schemaname='public'
                AND tablename NOT IN ('flyway_schema_history', 'legacy_occupancy_preflight_reports',
                                      'legacy_occupancy_backfill_readiness') ORDER BY tablename
                """)) {
            while (tables.next()) {
                String name = identifier(tables.getString(1));
                int count = Integer.parseInt(scalar(c, "SELECT count(*) FROM " + name));
                if (count == 0) continue;
                if (!TABLES.contains(name) || count > 100) throw new IllegalStateException("Unsupported rows: " + name);
                String json = scalar(c, "SELECT jsonb_agg(to_jsonb(t) ORDER BY to_jsonb(t))::text FROM " + name + " t");
                rows.put(name, count + ":" + hash(json));
            }
        }
        return rows;
    }

    static Snapshot snapshot(Connection c) throws Exception {
        var rows = snapshotRows(c);
        Map<String, Sequence> sequences = new LinkedHashMap<>();
        try (var s = c.createStatement(); var ids = s.executeQuery("""
                SELECT t.relname, a.attname, seq.relname
                FROM pg_class seq JOIN pg_depend d ON d.objid=seq.oid AND d.classid='pg_class'::regclass
                JOIN pg_class t ON d.refobjid=t.oid AND d.refclassid='pg_class'::regclass
                JOIN pg_attribute a ON a.attrelid=t.oid AND a.attnum=d.refobjsubid
                WHERE seq.relkind='S' AND seq.relnamespace='public'::regnamespace AND d.deptype IN ('a','i')
                ORDER BY seq.relname
                """)) {
            while (ids.next()) {
                String table = identifier(ids.getString(1)), column = identifier(ids.getString(2));
                String seq = identifier(ids.getString(3));
                try (var q = c.createStatement(); var state = q.executeQuery("SELECT last_value,is_called FROM " + seq)) {
                    state.next();
                    long last = state.getLong(1);
                    boolean used = state.getBoolean(2);
                    if (!used && last == 1 && !rows.containsKey(table)) continue;
                    if (!TABLES.contains(table)) throw new IllegalStateException("Unsupported sequence: " + seq);
                    long max = Long.parseLong(scalar(c, "SELECT coalesce(max(" + column + "),0) FROM " + table));
                    if (last < max || (!used && last == max)) throw new IllegalStateException("Unsafe next ID: " + seq);
                    sequences.put(seq, new Sequence(last, used));
                }
            }
        }
        return new Snapshot(Map.copyOf(rows), Map.copyOf(sequences));
    }

    private static String columns(Connection c, String table) throws SQLException {
        return scalar(c, "SELECT string_agg(quote_ident(column_name),',' ORDER BY ordinal_position) "
                + "FROM information_schema.columns WHERE table_schema='public' AND is_generated='NEVER' "
                + "AND table_name='" + table + "'");
    }

    static void transfer(Connection source, Connection target, Seal origin, Seal clean,
                         Snapshot checkpoint, boolean injectFailure) throws Exception {
        if (!source.isReadOnly() || source.getAutoCommit() || target.getAutoCommit()
                || !origin.database().matches("bd09_v39(_v40)?_[a-f0-9]{32}")
                || !clean.database().equals("bd09_v42_" + origin.database().substring(origin.database().lastIndexOf('_') + 1))
                || !seal(source).equals(origin) || !seal(target).equals(clean)
                || !checkpoint.equals(snapshot(source))) {
            throw new IllegalStateException("Checkpoint mismatch");
        }
        Snapshot empty = snapshot(target);
        if (!empty.rows().isEmpty() || !empty.sequences().isEmpty()) throw new IllegalStateException("Dirty target");

        var read = source.unwrap(PGConnection.class).getCopyAPI();
        var write = target.unwrap(PGConnection.class).getCopyAPI();
        try {
            for (String name : TABLES) {
                if (!checkpoint.rows().containsKey(name)) continue;
                String columns = columns(source, name);
                assertThat(columns(target, name)).isEqualTo(columns);
                String copy = "COPY public." + name + "(" + columns + ")";
                var data = new ByteArrayOutputStream();
                long n = read.copyOut(copy + " TO STDOUT (FORMAT BINARY)", data);
                assertThat(write.copyIn(copy + " FROM STDIN (FORMAT BINARY)",
                        new ByteArrayInputStream(data.toByteArray()))).isEqualTo(n);
            }
            try (var s = target.createStatement()) {
                s.execute("SET CONSTRAINTS ALL IMMEDIATE");
            }
            if (injectFailure) throw new SQLException("Injected failure after FK checks");
            assertThat(snapshotRows(target)).isEqualTo(checkpoint.rows());
            target.commit();
        } catch (Exception | AssertionError failure) {
            target.rollback();
            throw failure;
        }

        // PostgreSQL setval is not transactional. Only a fresh, unpublished target is eligible.
        // Any error from this point discards the entire target, never resume a partial transfer.
        try (var set = target.prepareStatement("SELECT setval(?::regclass, ?, ?)")) {
            for (var entry : checkpoint.sequences().entrySet()) {
                set.setString(1, "public." + entry.getKey());
                set.setLong(2, entry.getValue().value());
                set.setBoolean(3, entry.getValue().called());
                set.execute();
            }
        }
        assertThat(snapshot(target)).isEqualTo(checkpoint);
        assertThat(seal(target)).isEqualTo(clean);
        target.commit();
    }
}
