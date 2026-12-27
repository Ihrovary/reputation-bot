/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.dao.access.guild.reputation.sub;

import de.chojo.repbot.dao.access.guild.reputation.Reputation;
import de.chojo.repbot.dao.components.GuildHolder;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedChannel;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedDonor;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedLogEntry;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedMessage;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedPeriod;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedReceiver;
import de.chojo.repbot.util.QueryLoader;
import de.chojo.sadu.queries.api.call.Call;
import net.dv8tion.jda.api.entities.Guild;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static de.chojo.sadu.queries.converter.StandardValueConverter.INSTANT_TIMESTAMP;

/**
 * Access to the reputation data of a single calendar year in UTC.
 */
public class Wrapped implements GuildHolder {
    private static final String SUMMARY = QueryLoader.loadQuery("wrapped", "summary");
    private static final String TOP_RECEIVERS = QueryLoader.loadQuery("wrapped", "top_receivers");
    private static final String TOP_DONORS = QueryLoader.loadQuery("wrapped", "top_donors");
    private static final String TOP_CHANNELS = QueryLoader.loadQuery("wrapped", "top_channels");
    private static final String TOP_MESSAGES = QueryLoader.loadQuery("wrapped", "top_messages");
    private static final String LOG = QueryLoader.loadQuery("wrapped", "log");

    private final Reputation reputation;
    private final int year;

    public Wrapped(Reputation reputation, int year) {
        this.reputation = reputation;
        this.year = year;
    }

    public int year() {
        return year;
    }

    /**
     * Get the numbers of the year.
     *
     * @return list with the total numbers first, followed by all months with activity
     */
    public List<WrappedPeriod> summary() {
        return query(SUMMARY).single(yearCall()).map(WrappedPeriod::build).all();
    }

    public List<WrappedReceiver> topReceivers(int limit) {
        var resetDate = reputation.repGuild().settings().general().resetDate();
        return query(TOP_RECEIVERS)
                .single(yearCall().bind("previous_year_start", yearStart(year - 1), INSTANT_TIMESTAMP)
                                  .bind("reset_date", resetDate, INSTANT_TIMESTAMP)
                                  .bind("limit", limit))
                .map(WrappedReceiver::build)
                .all();
    }

    public List<WrappedDonor> topDonors(int limit) {
        return query(TOP_DONORS).single(yearCall().bind("limit", limit)).map(WrappedDonor::build).all();
    }

    public List<WrappedChannel> topChannels(int limit) {
        return query(TOP_CHANNELS).single(yearCall().bind("limit", limit)).map(WrappedChannel::build).all();
    }

    public List<WrappedMessage> topMessages(int limit) {
        return query(TOP_MESSAGES).single(yearCall().bind("limit", limit)).map(WrappedMessage::build).all();
    }

    /**
     * Get all votes of the year.
     *
     * @return list of votes, oldest first
     */
    public List<WrappedLogEntry> log() {
        return query(LOG).single(yearCall()).map(WrappedLogEntry::build).all();
    }

    private Call yearCall() {
        return call().bind("guild_id", guildId())
                     .bind("year_start", yearStart(year), INSTANT_TIMESTAMP)
                     .bind("year_end", yearStart(year + 1), INSTANT_TIMESTAMP);
    }

    private static Instant yearStart(int year) {
        return LocalDate.of(year, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    @Override
    public Guild guild() {
        return reputation.guild();
    }

    @Override
    public long guildId() {
        return reputation.guildId();
    }
}
