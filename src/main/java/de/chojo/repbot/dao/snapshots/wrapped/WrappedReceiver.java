/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

/**
 * A top receiver of a year.
 *
 * @param reputation current reputation, independent of the year
 * @param newcomer   true if the user was not one of the top receivers of the previous year
 */
public record WrappedReceiver(long rank, long userId, long upvotes, long downvotes, long reputation,
                              boolean newcomer) {
    public static WrappedReceiver build(Row row) throws SQLException {
        return new WrappedReceiver(row.getLong("rank"),
                row.getLong("user_id"),
                row.getLong("upvotes"),
                row.getLong("downvotes"),
                row.getLong("reputation"),
                row.getBoolean("newcomer"));
    }
}
