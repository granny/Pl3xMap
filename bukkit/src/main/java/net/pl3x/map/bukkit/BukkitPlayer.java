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
package net.pl3x.map.bukkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.server.level.ServerPlayer;
import net.pl3x.map.bukkit.util.SchedulerUtil;
import net.pl3x.map.core.Pl3xMap;
import net.pl3x.map.core.markers.Point;
import net.pl3x.map.core.player.Player;
import net.pl3x.map.core.world.World;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class BukkitPlayer extends Player {
    private final Plugin plugin;
    private final NamespacedKey hiddenKey;
    private final UUID uuid;
    private final String name;
    private final AtomicBoolean stopped = new AtomicBoolean();
    private final AtomicReference<@Nullable Runnable> cancelSnapshotTask = new AtomicReference<>();
    private final AtomicReference<@Nullable Boolean> pendingPersistentHidden = new AtomicReference<>();

    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile boolean persistentlyHidden;

    public BukkitPlayer(org.bukkit.entity.Player player) {
        this(Pl3xMapBukkit.getProvidingPlugin(Pl3xMapBukkit.class), player);
    }

    public BukkitPlayer(Plugin plugin, org.bukkit.entity.Player player) {
        super(player.getName(), player);
        this.plugin = plugin;
        this.hiddenKey = new NamespacedKey(plugin, "hidden");
        this.uuid = player.getUniqueId();
        this.name = player.getName();
        if (SchedulerUtil.isOwnedByCurrentRegion(player)) {
            updateSnapshot();
        }
        startSnapshotTask();
    }

    public void startSnapshotTask() {
        if (!SchedulerUtil.isFolia() || this.stopped.get() || this.cancelSnapshotTask.get() != null) {
            return;
        }
        Runnable cancel = SchedulerUtil.runEntityTaskTimer(
                this.plugin,
                getPlayer(),
                this::tickSnapshot,
                this::stopSnapshotTask,
                1L,
                1L
        );
        if (cancel != null) {
            if (this.stopped.get() || !this.cancelSnapshotTask.compareAndSet(null, cancel)) {
                cancel.run();
            } else if (this.stopped.get()) {
                stopSnapshotTask();
            }
        }
    }

    private void tickSnapshot() {
        if (!getPlayer().isOnline()) {
            stopSnapshotTask();
            return;
        }
        updateSnapshot();
    }

    public void stopSnapshotTask() {
        this.stopped.set(true);
        Runnable cancel = this.cancelSnapshotTask.getAndSet(null);
        if (cancel != null) {
            cancel.run();
        }
    }

    public void cleanup() {
        stopSnapshotTask();
        org.bukkit.entity.Player player = getPlayer();
        if (SchedulerUtil.isOwnedByCurrentRegion(player)) {
            flushPendingPersistentHidden(player);
        }
    }

    public void updateSnapshot() {
        org.bukkit.entity.Player player = getPlayer();
        flushPendingPersistentHidden(player);
        Location loc = player.getLocation();
        org.bukkit.World world = loc.getWorld() != null ? loc.getWorld() : player.getWorld();
        AttributeInstance attr = player.getAttribute(Attribute.ARMOR);
        int armorPoints = attr == null ? 0 : (int) Math.round(attr.getValue());
        this.snapshot = new Snapshot(
                world,
                Point.of(loc.getBlockX(), loc.getBlockZ()),
                loc.getYaw(),
                (int) Math.round(player.getHealth()),
                armorPoints,
                player.isInvisible(),
                player.hasMetadata("NPC"),
                player.getGameMode() == GameMode.SPECTATOR
        );
        if (this.pendingPersistentHidden.get() == null) {
            this.persistentlyHidden = readPersistentlyHidden(player);
        }
    }

    private boolean readPersistentlyHidden(org.bukkit.entity.Player player) {
        return player.getPersistentDataContainer().getOrDefault(this.hiddenKey, PersistentDataType.BYTE, (byte) 0) != 0;
    }

    private void writePersistentlyHidden(org.bukkit.entity.Player player, boolean hidden) {
        player.getPersistentDataContainer().set(this.hiddenKey, PersistentDataType.BYTE, (byte) (hidden ? 1 : 0));
    }

    private void flushPendingPersistentHidden(org.bukkit.entity.Player player) {
        Boolean pending = this.pendingPersistentHidden.get();
        if (pending == null) {
            return;
        }
        writePersistentlyHidden(player, pending);
        this.persistentlyHidden = pending;
        this.pendingPersistentHidden.compareAndSet(pending, null);
    }

    public @Nullable String getWorldName() {
        org.bukkit.World world = this.snapshot.world();
        return world != null ? world.getName() : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public org.bukkit.entity.Player getPlayer() {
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
        org.bukkit.World world = this.snapshot.world();
        if (world == null) {
            world = getPlayer().getWorld();
        }
        org.bukkit.World resolved = world;
        return Pl3xMap.api().getWorldRegistry().getOrDefault(resolved.getName(),
                () -> new BukkitWorld(((CraftWorld) resolved).getHandle(), resolved.getName()));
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
            ServerPlayer player = ((CraftPlayer) getPlayer()).getHandle();
            Property property = player.getGameProfile().properties().get("textures").stream().findFirst().orElse(null);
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
        return this.snapshot.npc();
    }

    @Override
    public boolean isSpectator() {
        return this.snapshot.spectator();
    }

    @Override
    public boolean isPersistentlyHidden() {
        Boolean pending = this.pendingPersistentHidden.get();
        return pending != null ? pending : this.persistentlyHidden;
    }

    @Override
    public void setPersistentlyHidden(boolean hidden) {
        org.bukkit.entity.Player player = getPlayer();
        if (SchedulerUtil.isOwnedByCurrentRegion(player)) {
            this.pendingPersistentHidden.set(null);
            writePersistentlyHidden(player, hidden);
            this.persistentlyHidden = hidden;
            return;
        }
        this.pendingPersistentHidden.set(hidden);
        this.persistentlyHidden = hidden;
        SchedulerUtil.runEntityTask(this.plugin, player, () -> flushPendingPersistentHidden(player), null);
    }

    @Override
    public String toString() {
        return "BukkitPlayer{"
                + "player=" + this.uuid
                + "}";
    }

    private record Snapshot(
            org.bukkit.@Nullable World world,
            Point position,
            float yaw,
            int health,
            int armorPoints,
            boolean invisible,
            boolean npc,
            boolean spectator
    ) {
        private static final Snapshot EMPTY = new Snapshot(null, Point.ZERO, 0.0F, 0, 0, false, false, false);
    }
}
