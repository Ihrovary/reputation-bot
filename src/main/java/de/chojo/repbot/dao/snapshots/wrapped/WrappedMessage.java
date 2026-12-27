/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

public record WrappedMessage(long messageId, long channelId, long upvotes) {
    public static WrappedMessage build(Row row) throws SQLException {
        return new WrappedMessage(row.getLong("target_message_id"), row.getLong("channel_id"), row.getLong("upvotes"));
    }
}
