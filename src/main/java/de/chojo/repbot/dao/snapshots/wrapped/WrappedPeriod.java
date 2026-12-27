/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

/**
 * Reputation numbers of a month or a whole year.
 *
 * @param month month from 1 to 12 or 0 when the numbers cover the whole year
 */
public record WrappedPeriod(int month, long upvotes, long downvotes, long donors, long receivers) {
    public static WrappedPeriod build(Row row) throws SQLException {
        return new WrappedPeriod(row.getInt("month"),
                row.getLong("upvotes"),
                row.getLong("downvotes"),
                row.getLong("donors"),
                row.getLong("receivers"));
    }

    public static WrappedPeriod empty(int month) {
        return new WrappedPeriod(month, 0, 0, 0, 0);
    }

    public boolean isEmpty() {
        return upvotes == 0 && downvotes == 0;
    }
}
