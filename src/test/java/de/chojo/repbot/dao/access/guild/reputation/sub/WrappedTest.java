/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.access.guild.reputation.sub;

import com.zaxxer.hikari.HikariDataSource;
import de.chojo.repbot.dao.access.guild.RepGuildId;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedChannel;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedDonor;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedMessage;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedPeriod;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedReceiver;
import de.chojo.repbot.dataconsistency.TestSQL;
import de.chojo.sadu.datasource.DataSourceCreator;
import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.postgresql.databases.PostgreSql;
import de.chojo.sadu.postgresql.mapper.PostgresqlMapper;
import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.updater.SqlUpdater;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WrappedTest {
    private static final long GUILD = 1;
    private static GenericContainer<?> container;
    private static HikariDataSource dataSource;

    @BeforeAll
    static void setup() throws IOException, SQLException {
        container = TestSQL.createContainer("postgres", "postgres");
        dataSource = DataSourceCreator.create(PostgreSql.get())
                                      .configure(conf -> conf.port(container.getFirstMappedPort()))
                                      .create()
                                      .usingUsername("postgres")
                                      .usingPassword("postgres")
                                      .forSchema("repbot_schema")
                                      .build();
        SqlUpdater.builder(dataSource, PostgreSql.get()).setSchemas("repbot_schema").execute();
        // Throw instead of logging errors
        QueryConfiguration.setDefault(QueryConfiguration.builder(dataSource)
                                                        .setThrowExceptions(true)
                                                        .setRowMapperRegistry(new RowMapperRegistry().register(PostgresqlMapper.getDefaultMapper()))
                                                        .build());

        // Previous year: 20 was already at the top.
        vote(10L, 20, 100, null, 500, 1, "2024-12-31T23:59:59Z");
        // First and last second of the year
        vote(10L, 20, 101, null, 500, 1, "2025-01-01T00:00:00Z");
        vote(11L, 20, 101, null, 500, 1, "2025-01-05T10:00:00Z");
        // Answer thanking for message 101
        vote(12L, 20, 102, 101L, 500, 1, "2025-03-05T10:00:00Z");
        vote(10L, 21, 103, null, 501, 5, "2025-03-06T10:00:00Z");
        vote(11L, 21, 103, null, 501, -5, "2025-12-31T23:59:59Z");
        vote(null, 21, 104, null, 501, 1, "2025-03-07T10:00:00Z");
        // Only downvotes
        vote(10L, 22, 105, null, 501, -1, "2025-03-08T10:00:00Z");
        // Scheduled for deletion
        vote(10L, 23, 106, null, 501, 1, "2025-03-09T10:00:00Z");
        execute("INSERT INTO cleanup_schedule(guild_id, user_id) VALUES (1, 23)");
        // Next year and another guild
        vote(10L, 20, 107, null, 500, 1, "2026-01-01T00:00:00Z");
        execute("INSERT INTO reputation_log(guild_id, donor_id, receiver_id, message_id, channel_id, received) VALUES (2, 10, 20, 108, 500, '2025-05-05')");
        execute("INSERT INTO reputation_offset(guild_id, user_id, amount) VALUES (1, 20, 5)");
    }

    @AfterAll
    static void tearDown() {
        dataSource.close();
        container.stop();
    }

    @Test
    void summary() {
        assertEquals(List.of(
                new WrappedPeriod(0, 6, 2, 3, 4),
                new WrappedPeriod(1, 2, 0, 2, 1),
                new WrappedPeriod(3, 4, 1, 2, 4),
                new WrappedPeriod(12, 0, 1, 1, 1)), wrapped(2025).summary());
    }

    @Test
    void emptyYear() {
        assertTrue(wrapped(2020).summary().get(0).isEmpty());
        assertTrue(wrapped(2020).topReceivers(10).isEmpty());
        assertTrue(wrapped(2020).log().isEmpty());
    }

    @Test
    void topReceivers() {
        assertEquals(List.of(
                // 5 votes over all years and an offset of 5
                new WrappedReceiver(1, 20, 3, 0, 10, false),
                new WrappedReceiver(2, 21, 2, 1, 1, true)), wrapped(2025).topReceivers(10));
    }

    @Test
    void noNewcomerWithoutPreviousYear() {
        assertFalse(wrapped(2024).topReceivers(10).get(0).newcomer());
    }

    @Test
    void topDonors() {
        assertEquals(List.of(
                new WrappedDonor(1, 10, 3),
                new WrappedDonor(2, 11, 1),
                new WrappedDonor(3, 12, 1)), wrapped(2025).topDonors(10));
    }

    @Test
    void topChannelsAndMessages() {
        assertEquals(List.of(new WrappedChannel(500, 3, 0), new WrappedChannel(501, 3, 2)),
                wrapped(2025).topChannels(10));
        assertEquals(new WrappedMessage(101, 500, 3), wrapped(2025).topMessages(10).get(0));
        assertEquals(1, wrapped(2025).topMessages(1).size());
    }

    @Test
    void log() {
        var log = wrapped(2025).log();
        assertEquals(8, log.size());
        assertEquals(Instant.parse("2025-01-01T00:00:00Z"), log.get(0).received());
        assertEquals(Instant.parse("2025-12-31T23:59:59Z"), log.get(7).received());
        assertFalse(log.get(7).isUpvote());
    }

    private static Wrapped wrapped(int year) {
        return new RepGuildId(GUILD, null).reputation().wrapped(year);
    }

    private static void vote(Long donor, long receiver, long message, Long refMessage, long channel, int amount, String received) throws SQLException {
        // Same conversion as the bot, which stores the time in the timezone of the session.
        execute("""
                INSERT INTO reputation_log(guild_id, donor_id, receiver_id, message_id, ref_message_id, channel_id, amount, received)
                VALUES (1, %s, %s, %s, %s, %s, %s, '%s'::TIMESTAMPTZ)
                """.formatted(donor, receiver, message, refMessage, channel, amount, received));
    }

    private static void execute(String sql) throws SQLException {
        try (var conn = dataSource.getConnection(); var stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }
}
