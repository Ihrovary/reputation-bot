/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.snapshots.wrapped;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

public record WrappedDonor(long rank, long userId, long upvotes) {
    public static WrappedDonor build(Row row) throws SQLException {
        return new WrappedDonor(row.getLong("rank"), row.getLong("user_id"), row.getLong("upvotes"));
    }
}
