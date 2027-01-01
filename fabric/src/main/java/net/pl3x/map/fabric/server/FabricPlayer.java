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
package net.pl3x.map.fabric.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.pl3x.map.core.Pl3xMap;
import net.pl3x.map.core.markers.Point;
import net.pl3x.map.core.player.Player;
import net.pl3x.map.core.world.World;
import net.pl3x.map.fabric.server.duck.AccessServerPlayer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class FabricPlayer extends Player {
    private final UUID uuid;
    private final String name;

    private volatile Snapshot snapshot;
    private volatile boolean persistentlyHidden;

    public FabricPlayer(ServerPlayer player) {
        super(player.getScoreboardName(), player);
        this.uuid = player.getUUID();
        this.name = player.getScoreboardName();
        this.snapshot = captureSnapshot(player);
        this.persistentlyHidden = ((AccessServerPlayer) player).pl3xMap$isHidden();
    }

    @Override
    public void setPlayer(Object player) {
        super.setPlayer(player);
        updateSnapshot();
    }

    public void updateSnapshot() {
        ServerPlayer player = getPlayer();
        this.snapshot = captureSnapshot(player);
        this.persistentlyHidden = ((AccessServerPlayer) player).pl3xMap$isHidden();
    }

    private static Snapshot captureSnapshot(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        String worldName = level.dimension().identifier().toString();
        Vec3 loc = player.position();
        AttributeInstance attr = player.getAttribute(Attributes.ARMOR);
        int armorPoints = attr == null ? 0 : (int) Math.round(attr.getValue());
        return new Snapshot(
                level,
                worldName,
                Point.of(loc.x(), loc.z()),
                player.getYRot(),
                Math.round(player.getHealth()),
                armorPoints,
                player.isInvisible(),
                player.isSpectator()
        );
    }

    public String getWorldName() {
        return this.snapshot.worldName();
    }

    @Override
    @SuppressWarnings("unchecked")
    public ServerPlayer getPlayer() {
        return super.getPlayer();
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public UUID getUUID() {
        return this.uuid;
    }

    @Override
    public World getWorld() {
        Snapshot current = this.snapshot;
        return Pl3xMap.api().getWorldRegistry().getOrDefault(current.worldName(),
                () -> new FabricWorld(current.level(), current.worldName()));
    }

    @Override
    public Point getPosition() {
        return this.snapshot.position();
    }

    @Override
    public float getYaw() {
        return this.snapshot.yaw();
    }

    @Override
    public int getHealth() {
        return this.snapshot.health();
    }

    @Override
    public int getArmorPoints() {
        return this.snapshot.armorPoints();
    }

    @Override
    public @Nullable URL getSkin() {
        try {
            Property property = getPlayer().getGameProfile().properties().get("textures").stream().findFirst().orElse(null);
            if (property == null) {
                return null;
            }
            String json = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
            JsonElement jsonElement = JsonParser.parseString(json);
            if (!jsonElement.isJsonObject()) {
                return null;
            }
            JsonObject jsonObject = jsonElement.getAsJsonObject().getAsJsonObject("textures");
            if (jsonObject == null) {
                return null;
            }
            JsonObject skin = jsonObject.get("SKIN").getAsJsonObject();
            if (skin == null) {
                return null;
            }
            String url = skin.get("url").getAsString();
            if (url == null) {
                return null;
            }
            return new URI(url).toURL();
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public boolean isInvisible() {
        return this.snapshot.invisible();
    }

    @Override
    public boolean isNPC() {
        return false;
    }

    @Override
    public boolean isSpectator() {
        return this.snapshot.spectator();
    }

    @Override
    public boolean isPersistentlyHidden() {
        return this.persistentlyHidden;
    }

    @Override
    public void setPersistentlyHidden(boolean hidden) {
        ((AccessServerPlayer) getPlayer()).pl3xMap$setHidden(hidden);
        this.persistentlyHidden = hidden;
    }

    @Override
    public String toString() {
        return "FabricPlayer{"
                + "player=" + this.uuid
                + "}";
    }

    private record Snapshot(
            ServerLevel level,
            String worldName,
            Point position,
            float yaw,
            int health,
            int armorPoints,
            boolean invisible,
            boolean spectator
    ) {
    }
}
