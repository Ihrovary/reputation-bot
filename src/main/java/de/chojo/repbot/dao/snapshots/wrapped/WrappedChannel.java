/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

public record WrappedChannel(long channelId, long upvotes, long downvotes) {
    public static WrappedChannel build(Row row) throws SQLException {
        return new WrappedChannel(row.getLong("channel_id"), row.getLong("upvotes"), row.getLong("downvotes"));
    }
}
