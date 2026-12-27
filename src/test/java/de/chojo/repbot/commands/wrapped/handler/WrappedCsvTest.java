/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.commands.wrapped.handler;

import de.chojo.repbot.dao.snapshots.wrapped.WrappedLogEntry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WrappedCsvTest {
    @Test
    void create() {
        var time = Instant.parse("2025-02-03T04:05:06Z");
        var csv = WrappedCsv.create(List.of(
                        new WrappedLogEntry(time, 1, 2, 5, 9),
                        new WrappedLogEntry(time, 0, 3, -1, 8)),
                Map.of(1L, "=a\"b", 2L, "Оля, О")::get, Map.of(9L, "general")::get);

        assertEquals("""
                \uFEFFdate_utc,donor,donor_id,receiver,receiver_id,vote,channel,channel_id
                2025-02-03 04:05:06,"'=a""b",1,"Оля, О",2,upvote,"general",9
                2025-02-03 04:05:06,,,,3,downvote,,8
                """.replace("\n", "\r\n"), new String(csv, StandardCharsets.UTF_8));
    }
}
