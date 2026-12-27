/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.commands.wrapped.handler;

import de.chojo.repbot.dao.snapshots.wrapped.WrappedLogEntry;

import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongFunction;

/**
 * Exports votes as csv.
 */
public final class WrappedCsv {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    // Required for Excel to detect the encoding
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    private WrappedCsv() {
        throw new UnsupportedOperationException("This is a utility class.");
    }

    /**
     * Creates the csv file.
     *
     * @param entries     votes
     * @param userName    provides the name for a user id. Might return null if unknown
     * @param channelName provides the name for a channel id. Might return null if unknown
     * @return content of the file
     */
    public static byte[] create(List<WrappedLogEntry> entries, LongFunction<String> userName, LongFunction<String> channelName) {
        var csv = new StringBuilder(BYTE_ORDER_MARK)
                .append("date_utc,donor,donor_id,receiver,receiver_id,vote,channel,channel_id\r\n");
        for (var entry : entries) {
            csv.append(DATE.format(entry.received())).append(',')
               .append(escape(userName.apply(entry.donorId()))).append(',')
               .append(id(entry.donorId())).append(',')
               .append(escape(userName.apply(entry.receiverId()))).append(',')
               .append(id(entry.receiverId())).append(',')
               .append(entry.isUpvote() ? "upvote" : "downvote").append(',')
               .append(escape(channelName.apply(entry.channelId()))).append(',')
               .append(id(entry.channelId())).append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String id(long id) {
        return id == 0 ? "" : String.valueOf(id);
    }

    private static String escape(String value) {
        if (value == null || value.isEmpty()) return "";
        // Names are chosen by users. Avoid that spreadsheets interpret them as formula.
        var safe = "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
