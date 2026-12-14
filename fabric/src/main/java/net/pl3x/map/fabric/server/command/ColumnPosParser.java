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

import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.pl3x.map.core.command.Sender;
import net.pl3x.map.core.command.exception.PointParseException;
import net.pl3x.map.core.markers.Point;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.ParserDescriptor;
import org.incendo.cloud.suggestion.BlockingSuggestionProvider;
import org.jspecify.annotations.NullMarked;

/**
 * Parses a block column as {@code <x> <z>}. Each value can be absolute or relative to the sender ({@code ~}, {@code ~5}).
 */
@NullMarked
public class ColumnPosParser implements ArgumentParser<Sender, Point>, BlockingSuggestionProvider.Strings<Sender> {
    public static ParserDescriptor<Sender, Point> columnPosParser() {
        return ParserDescriptor.of(new ColumnPosParser(), Point.class);
    }

    @Override
    public ArgumentParseResult<Point> parse(CommandContext<Sender> context, CommandInput input) {
        if (input.remainingTokens() < 2) {
            return ArgumentParseResult.failure(new PointParseException(input.remainingInput(), PointParseException.INVALID_FORMAT));
        }
        Vec3 origin = context.sender().<CommandSourceStack>getSender().getPosition();
        String rawX = input.readString();
        String rawZ = input.readString();
        try {
            return ArgumentParseResult.success(Point.of(coordinate(rawX, origin.x), coordinate(rawZ, origin.z)));
        } catch (NumberFormatException e) {
            return ArgumentParseResult.failure(new PointParseException(rawX + " " + rawZ, PointParseException.INVALID_FORMAT));
        }
    }

    private static int coordinate(String raw, double origin) {
        double value;
        if (raw.startsWith("~")) {
            String offset = raw.substring(1);
            value = origin + (offset.isEmpty() ? 0 : Double.parseDouble(offset));
        } else {
            value = Double.parseDouble(raw);
        }
        // same limit as vanilla's column position argument
        if (!Double.isFinite(value) || Math.abs(value) > Level.MAX_LEVEL_SIZE) {
            throw new NumberFormatException(raw);
        }
        return Mth.floor(value);
    }

    @Override
    public Iterable<String> stringSuggestions(CommandContext<Sender> context, CommandInput input) {
        return List.of("~");
    }
}
