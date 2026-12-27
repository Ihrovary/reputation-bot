/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.commands.wrapped.handler;

import de.chojo.jdautil.interactions.slash.structure.handler.SlashHandler;
import de.chojo.jdautil.localization.LocalizationContext;
import de.chojo.jdautil.localization.util.LocalizedEmbedBuilder;
import de.chojo.jdautil.localization.util.Replacement;
import de.chojo.jdautil.util.MentionUtil;
import de.chojo.jdautil.wrapper.EventContext;
import de.chojo.repbot.dao.access.guild.reputation.sub.Wrapped;
import de.chojo.repbot.dao.provider.GuildRepository;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedDonor;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedLogEntry;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedPeriod;
import de.chojo.repbot.dao.snapshots.wrapped.WrappedReceiver;
import de.chojo.repbot.util.Colors;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.ImageProxy;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.slf4j.LoggerFactory.getLogger;

public class Show implements SlashHandler {
    private static final Logger log = getLogger(Show.class);
    private static final int TOP_SIZE = 10;
    // Discord allows to request up to 100 members at once.
    private static final int MEMBER_CHUNK_SIZE = 100;
    private static final int AVATAR_SIZE = 1024;
    private static final String MESSAGE_LINK = "https://discord.com/channels/%s/%s/%s";

    private final GuildRepository guildRepository;

    public Show(GuildRepository guildRepository) {
        this.guildRepository = guildRepository;
    }

    @Override
    public void onSlashCommand(SlashCommandInteractionEvent event, EventContext context) {
        // The log shows who downvoted whom. Therefore, the result is only visible to the executing user.
        event.deferReply(true).complete();

        var guild = event.getGuild();
        var year = event.getOption("year").getAsInt();
        var wrapped = guildRepository.guild(guild).reputation().wrapped(year);
        var localizer = context.guildLocalizer();

        var summary = wrapped.summary();
        if (summary.isEmpty() || summary.get(0).isEmpty()) {
            event.getHook().editOriginal(localizer.localize("command.wrapped.message.empty",
                    Replacement.create("YEAR", year))).complete();
            return;
        }

        var locale = Locale.forLanguageTag(localizer.localizer().getGuildLocale(guild).getLocale());
        var embeds = new ArrayList<MessageEmbed>();
        embeds.add(summaryEmbed(wrapped, summary, localizer, locale));
        var receivers = wrapped.topReceivers(TOP_SIZE);
        var donors = wrapped.topDonors(TOP_SIZE);
        embeds.add(receiverEmbed(wrapped, receivers, localizer));
        embeds.add(donorEmbed(wrapped, donors, localizer));
        embeds.add(locationEmbed(wrapped, localizer));

        var file = createLogFile(guild, wrapped);
        if (file == null) {
            event.getHook().editOriginalEmbeds(embeds)
                 .setContent(localizer.localize("command.wrapped.message.logTooLarge"))
                 .complete();
        } else {
            event.getHook().editOriginalEmbeds(embeds).setFiles(file).complete();
        }

        sendUsers(event, wrapped, receivers, donors, localizer);
    }

    /**
     * Sends the users of both rankings with their display name and avatar.
     * An embed can only show a single avatar next to a name. Therefore, every user gets an own embed.
     */
    private void sendUsers(SlashCommandInteractionEvent event, Wrapped wrapped, List<WrappedReceiver> receivers, List<WrappedDonor> donors, LocalizationContext localizer) {
        var placements = new LinkedHashMap<Long, List<String>>();
        receivers.forEach(entry -> placements.computeIfAbsent(entry.userId(), id -> new ArrayList<>())
                                             .add(placement("command.wrapped.message.users.receiver", entry.rank(), entry.upvotes(), localizer)));
        donors.forEach(entry -> placements.computeIfAbsent(entry.userId(), id -> new ArrayList<>())
                                          .add(placement("command.wrapped.message.users.donor", entry.rank(), entry.upvotes(), localizer)));
        if (placements.isEmpty()) return;

        var members = retrieveMembers(event.getGuild(), List.copyOf(placements.keySet()));
        var embeds = new ArrayList<MessageEmbed>();
        placements.forEach((id, lines) -> embeds.add(userEmbed(event.getJDA(), id, members.get(id), lines)));

        for (var start = 0; start < embeds.size(); start += Message.MAX_EMBED_COUNT) {
            var message = event.getHook()
                               .sendMessageEmbeds(embeds.subList(start, Math.min(embeds.size(), start + Message.MAX_EMBED_COUNT)))
                               .setEphemeral(true);
            if (start == 0) {
                message.setContent(localizer.localize("command.wrapped.message.users.title", Replacement.create("YEAR", wrapped.year())));
            }
            message.complete();
        }
    }

    private static String placement(String key, long rank, long upvotes, LocalizationContext localizer) {
        return localizer.localize(key, Replacement.create("RANK", rank), Replacement.create("COUNT", upvotes));
    }

    private static MessageEmbed userEmbed(JDA jda, long id, Member member, List<String> placements) {
        String name = String.valueOf(id);
        ImageProxy avatar = null;
        if (member != null) {
            name = member.getEffectiveName();
            avatar = member.getEffectiveAvatar();
        } else {
            try {
                // The user left the guild
                var user = jda.retrieveUserById(id).complete();
                name = user.getEffectiveName();
                avatar = user.getEffectiveAvatar();
            } catch (ErrorResponseException e) {
                log.debug("Could not retrieve user {}", id, e);
            }
        }
        // Names are chosen by users and must not be localized. That's why this is not a localized builder.
        return new EmbedBuilder()
                .setColor(Colors.Pastel.ORANGE)
                .setAuthor(name, avatar == null ? null : avatar.getUrl(AVATAR_SIZE), avatar == null ? null : avatar.getUrl())
                .setDescription(MentionUtil.user(id) + "\n" + String.join("\n", placements))
                .build();
    }

    private MessageEmbed summaryEmbed(Wrapped wrapped, List<WrappedPeriod> summary, LocalizationContext localizer, Locale locale) {
        var total = summary.get(0);
        return embed(wrapped, localizer, "command.wrapped.message.summary.title")
                .setColor(Colors.Pastel.BLUE)
                .setDescription("""
                        👍 $command.wrapped.message.upvotes$: **%d**
                        👎 $command.wrapped.message.downvotes$: **%d**
                        🎁 $command.wrapped.message.summary.donors$: **%d**
                        🏅 $command.wrapped.message.summary.receivers$: **%d**
                        """.formatted(total.upvotes(), total.downvotes(), total.donors(), total.receivers()))
                .addField("command.wrapped.message.summary.months",
                        monthTable(wrapped.year(), summary.subList(1, summary.size()), localizer, locale), false)
                .build();
    }

    private String monthTable(int year, List<WrappedPeriod> periods, LocalizationContext localizer, Locale locale) {
        var months = periods.stream().collect(Collectors.toMap(WrappedPeriod::month, Function.identity()));
        var rows = new ArrayList<List<String>>();
        rows.add(List.of("", "+", "-",
                localizer.localize("command.wrapped.message.summary.donorsShort"),
                localizer.localize("command.wrapped.message.summary.receiversShort")));
        for (var month : Month.values()) {
            // Do not show months which are not reached yet.
            if (YearMonth.of(year, month).isAfter(YearMonth.now(ZoneOffset.UTC))) break;
            var period = months.getOrDefault(month.getValue(), WrappedPeriod.empty(month.getValue()));
            rows.add(List.of(month.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                    String.valueOf(period.upvotes()), String.valueOf(period.downvotes()),
                    String.valueOf(period.donors()), String.valueOf(period.receivers())));
        }

        // Keep the table as narrow as possible, since lines get wrapped on mobile devices.
        var widths = IntStream.range(0, rows.get(0).size())
                              .map(column -> rows.stream().mapToInt(row -> row.get(column).length()).max().orElse(0))
                              .toArray();
        var lines = rows.stream()
                        .map(row -> IntStream.range(0, widths.length)
                                             .mapToObj(column -> column == 0
                                                     ? StringUtils.rightPad(row.get(column), widths[column])
                                                     : StringUtils.leftPad(row.get(column), widths[column]))
                                             .collect(Collectors.joining(" ")))
                        .toList();
        return "```\n" + String.join("\n", lines) + "\n```";
    }

    private MessageEmbed receiverEmbed(Wrapped wrapped, List<WrappedReceiver> receivers, LocalizationContext localizer) {
        var lines = receivers.stream()
                             .map(entry -> "`%2d` **|** %s ➜ 👍 **%d** 👎 %d ⭐ %d%s".formatted(entry.rank(), MentionUtil.user(entry.userId()),
                                     entry.upvotes(), entry.downvotes(), entry.reputation(), entry.newcomer() ? " 🆕" : ""))
                             .toList();
        var hasNewcomer = receivers.stream().anyMatch(WrappedReceiver::newcomer);
        var legend = hasNewcomer
                ? "$command.wrapped.message.receivers.legendNewcomer$"
                : "$command.wrapped.message.receivers.legend$";
        // Not using the footer here, because emojis are not rendered properly there.
        return embed(wrapped, localizer, "command.wrapped.message.receivers.title")
                .setColor(Colors.Pastel.YELLOW)
                .setDescription(joinLines(lines) + "\n-# " + legend)
                .build();
    }

    private MessageEmbed donorEmbed(Wrapped wrapped, List<WrappedDonor> donors, LocalizationContext localizer) {
        var lines = donors.stream()
                          .map(entry -> "`%2d` **|** %s ➜ 👍 **%d**".formatted(entry.rank(), MentionUtil.user(entry.userId()), entry.upvotes()))
                          .toList();
        return embed(wrapped, localizer, "command.wrapped.message.donors.title")
                .setColor(Colors.Pastel.GREEN)
                .setDescription(joinLines(lines))
                .build();
    }

    private MessageEmbed locationEmbed(Wrapped wrapped, LocalizationContext localizer) {
        var channels = wrapped.topChannels(TOP_SIZE).stream()
                              .map(entry -> "%s ➜ 👍 **%d** 👎 %d".formatted(MentionUtil.channel(entry.channelId()), entry.upvotes(), entry.downvotes()))
                              .toList();
        var messages = wrapped.topMessages(TOP_SIZE).stream()
                              .map(entry -> "%s ➜ 👍 **%d** [↗](%s)".formatted(MentionUtil.channel(entry.channelId()), entry.upvotes(),
                                      MESSAGE_LINK.formatted(wrapped.guildId(), entry.channelId(), entry.messageId())))
                              .toList();
        // The message list exceeds the size limit of a field because of the links.
        return embed(wrapped, localizer, "command.wrapped.message.locations.title")
                .setColor(Colors.Pastel.PURPLE)
                .setDescription("**$command.wrapped.message.locations.channels$**\n%s\n\n**$command.wrapped.message.locations.messages$**\n%s"
                        .formatted(joinLines(channels), joinLines(messages)))
                .build();
    }

    private static LocalizedEmbedBuilder embed(Wrapped wrapped, LocalizationContext localizer, String title) {
        return new LocalizedEmbedBuilder(localizer).setTitle(title, Replacement.create("YEAR", wrapped.year()));
    }

    private static String joinLines(List<String> lines) {
        return lines.isEmpty() ? "*$ranking.empty$*" : String.join("\n", lines);
    }

    /**
     * Creates a file containing all votes of the year. The file gets compressed when it is too large to be uploaded.
     *
     * @return file or null if even the compressed file is too large.
     */
    private FileUpload createLogFile(Guild guild, Wrapped wrapped) {
        var entries = wrapped.log();
        var names = resolveUserNames(guild, entries);
        var csv = WrappedCsv.create(entries, names::get, id -> {
            var channel = guild.getGuildChannelById(id);
            return channel == null ? null : channel.getName();
        });

        var name = "reputation-log-" + wrapped.year();
        if (csv.length <= guild.getMaxFileSize()) return FileUpload.fromData(csv, name + ".csv");

        var zip = zip(name + ".csv", csv);
        if (zip.length <= guild.getMaxFileSize()) return FileUpload.fromData(zip, name + ".zip");
        log.warn("Reputation log of guild {} for {} is too large to be uploaded", guild.getIdLong(), wrapped.year());
        return null;
    }

    private Map<Long, String> resolveUserNames(Guild guild, List<WrappedLogEntry> entries) {
        var ids = entries.stream()
                         .flatMapToLong(entry -> LongStream.of(entry.donorId(), entry.receiverId()))
                         .filter(id -> id != 0)
                         .distinct()
                         .boxed()
                         .toList();
        return retrieveMembers(guild, ids).values().stream()
                                          .collect(Collectors.toMap(Member::getIdLong, member -> member.getUser().getName()));
    }

    /**
     * Retrieves members by id. Users which are not on the guild are missing in the result.
     */
    private static Map<Long, Member> retrieveMembers(Guild guild, List<Long> ids) {
        var members = new HashMap<Long, Member>();
        for (var start = 0; start < ids.size(); start += MEMBER_CHUNK_SIZE) {
            var chunk = ids.subList(start, Math.min(ids.size(), start + MEMBER_CHUNK_SIZE));
            try {
                guild.retrieveMembersByIds(chunk).setTimeout(Duration.ofSeconds(10)).get()
                     .forEach(member -> members.put(member.getIdLong(), member));
            } catch (RuntimeException e) {
                // Members are only used to show names. The id is always available.
                log.warn("Could not retrieve members on guild {}", guild.getIdLong(), e);
                break;
            }
        }
        return members;
    }

    private static byte[] zip(String fileName, byte[] content) {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(fileName));
            zip.write(content);
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
