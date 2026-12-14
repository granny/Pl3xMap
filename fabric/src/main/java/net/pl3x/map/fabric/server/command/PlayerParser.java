/*
 * MIT License
 *
 * Copyright (c) 2020-2023 William Blake Galbreath
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package net.pl3x.map.fabric.server.command;

import java.util.stream.Collectors;
import net.pl3x.map.core.Pl3xMap;
import net.pl3x.map.core.command.Sender;
import net.pl3x.map.core.command.exception.PlayerParseException;
import net.pl3x.map.core.player.Player;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.ParserDescriptor;
import org.incendo.cloud.suggestion.BlockingSuggestionProvider;
import org.jspecify.annotations.NullMarked;

/**
 * Parses the name of an online player.
 */
@NullMarked
public class PlayerParser implements ArgumentParser<Sender, Player>, BlockingSuggestionProvider.Strings<Sender> {
    public static ParserDescriptor<Sender, Player> playerParser() {
        return ParserDescriptor.of(new PlayerParser(), Player.class);
    }

    @Override
    public ArgumentParseResult<Player> parse(CommandContext<Sender> context, CommandInput input) {
        if (!input.hasRemainingInput(true)) {
            return ArgumentParseResult.failure(new PlayerParseException(null, PlayerParseException.MUST_SPECIFY_PLAYER));
        }
        String name = input.peekString();
        Player player = Pl3xMap.api().getPlayerRegistry().get(name);
        if (player == null) {
            return ArgumentParseResult.failure(new PlayerParseException(name, PlayerParseException.NO_SUCH_PLAYER));
        }
        input.readString();
        return ArgumentParseResult.success(player);
    }

    @Override
    public Iterable<String> stringSuggestions(CommandContext<Sender> context, CommandInput input) {
        return Pl3xMap.api().getPlayerRegistry().values().stream()
                .map(Player::getName)
                .collect(Collectors.toList());
    }
}
