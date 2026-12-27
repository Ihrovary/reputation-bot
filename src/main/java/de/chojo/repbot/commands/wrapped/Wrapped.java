/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
package de.chojo.repbot.commands.wrapped;

import de.chojo.jdautil.interactions.slash.Slash;
import de.chojo.jdautil.interactions.slash.provider.SlashCommand;
import de.chojo.repbot.commands.wrapped.handler.Show;
import de.chojo.repbot.dao.provider.GuildRepository;

import static de.chojo.jdautil.interactions.slash.Argument.integer;

public class Wrapped extends SlashCommand {
    private static final int MIN_YEAR = 2015;
    private static final int MAX_YEAR = 2100;

    public Wrapped(GuildRepository guildRepository) {
        super(Slash.of("wrapped", "command.wrapped.description")
                   .guildOnly()
                   .adminCommand()
                   .command(new Show(guildRepository))
                   .argument(integer("year", "command.wrapped.options.year.description")
                           .min(MIN_YEAR)
                           .max(MAX_YEAR)
                           .asRequired())
        );
    }
}
