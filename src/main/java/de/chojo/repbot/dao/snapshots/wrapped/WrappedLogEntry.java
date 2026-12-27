/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;
import java.time.Instant;

/**
 * A raw vote.
 *
 * @param donorId id of the donor or 0 if the donor is unknown
 */
public record WrappedLogEntry(Instant received, long donorId, long receiverId, int amount, long channelId) {
    public static WrappedLogEntry build(Row row) throws SQLException {
        return new WrappedLogEntry(row.getTimestamp("received").toInstant(),
                row.getLong("donor_id"),
                row.getLong("receiver_id"),
                row.getInt("amount"),
                row.getLong("channel_id"));
    }

    public boolean isUpvote() {
        return amount > 0;
    }
}
