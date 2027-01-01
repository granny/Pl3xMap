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

import com.google.common.collect.ImmutableList;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.platform.AudienceProvider;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.VegetationFeatures;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.pl3x.map.bukkit.util.SchedulerUtil;
import net.pl3x.map.core.Pl3xMap;
import net.pl3x.map.core.log.Logger;
import net.pl3x.map.core.player.Player;
import net.pl3x.map.core.registry.BiomeRegistry;
import net.pl3x.map.core.registry.BlockRegistry;
import net.pl3x.map.core.world.World;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class Pl3xMapImpl extends Pl3xMap {
    @SuppressWarnings("deprecation")
    private final RandomSource randomSource = RandomSource.createThreadSafe();
    private final JavaPlugin plugin;

    private BukkitAudiences adventure;
    private Path jarPath;
    private Map<Biome, List<Feature>> biomeFeatureCache = new LinkedHashMap<>();
    ArrayList<ResourceKey<Feature>> canSpawnFromBonemealList = new ArrayList<>(10);

    public Pl3xMapImpl(JavaPlugin plugin) {
        super(true);
        this.plugin = plugin;
    }

    @Override
    public void enable() {
        this.adventure = BukkitAudiences.create(this.plugin);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_DEFAULT);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_FLOWER_FOREST);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_SWAMP);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_PLAIN);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_MEADOW);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_CHERRY);
        canSpawnFromBonemealList.add(VegetationFeatures.WILDFLOWER);
        canSpawnFromBonemealList.add(VegetationFeatures.FLOWER_PALE_GARDEN);
        super.enable();
    }

    @Override
    public void disable() {
        for (Player player : getPlayerRegistry().values()) {
            if (player instanceof BukkitPlayer bukkitPlayer) {
                bukkitPlayer.cleanup();
            }
        }
        super.disable();
        if (this.adventure != null) {
            this.adventure.close();
            this.adventure = null;
        }
    }

    void updatePlayerSnapshots() {
        if (!isEnabled()) {
            return;
        }
        for (Player player : getPlayerRegistry().values()) {
            if (player instanceof BukkitPlayer bukkitPlayer && bukkitPlayer.getPlayer().isOnline()) {
                bukkitPlayer.updateSnapshot();
            }
        }
    }

    @Override
    public String getPlatform() {
        String name = Bukkit.getName();
        if ("CraftBukkit".equals(name)) {
            // Spigot erroneously reports itself as CraftBukkit,
            // so we have to check for it specifically :/
            try {
                Class.forName("org.spigotmc.SpigotConfig");
                return "spigot";
            } catch (Throwable ignore) {
            }
        }
        return name.toLowerCase(Locale.ROOT);
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getVersion() {
        return this.plugin.getDescription().getVersion();
    }

    @Override
    public int getMaxPlayers() {
        return Bukkit.getMaxPlayers();
    }

    @Override
    public boolean getOnlineMode() {
        return Bukkit.getOnlineMode();
    }

    @Override
    public String getServerVersion() {
        return Bukkit.getVersion();
    }

    @Override
    public AudienceProvider adventure() {
        if (this.adventure == null) {
            throw new IllegalStateException("Tried to access Adventure without a running server!");
        }
        return this.adventure;
    }

    @Override
    public Path getMainDir() {
        return this.plugin.getDataFolder().toPath();
    }

    @Override
    public Path getJarPath() {
        if (this.jarPath == null) {
            try {
                this.jarPath = Path.of(Pl3xMap.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        }
        return this.jarPath;
    }

    @Override
    public int getColorForPower(byte power) {
        return RedstoneWireBlock.getColorForPower(Mth.clamp(power, 0, 15));
    }

    private List<Feature> getBoneMealFeatures(Biome biome) {
        // https://github.com/Draradech/FlowerMap (CC0-1.0 license)
        // the biomes created from the builtin registry are missing tags
        // with the new can_spawn_from_bonemeal tag for vegetation features we can no longer just call getFlowerFeatures (now called getBonemealFeatures)
        // iterate through the feature stream and collect matching features manually
        if (!biomeFeatureCache.containsKey(biome)) {
            biomeFeatureCache.put(biome,
                    biome.getGenerationSettings().features().stream()
                            .flatMap(HolderSet::stream)
                            .flatMap(feature -> ((PlacedFeature) feature.value()).getFeatures())
                            .filter(feature -> {
                                Optional<ResourceKey<Feature>> key = feature.unwrapKey();
                                return key.isPresent() && canSpawnFromBonemealList.contains(key.get());
                            })
                            .map(Holder::value)
                            .collect(ImmutableList.toImmutableList()));
        }
        return biomeFeatureCache.get(biome);
    }

    @Override
    public net.pl3x.map.core.world.@Nullable Block getFlower(World world, net.pl3x.map.core.world.Biome biome, int blockX, int blockY, int blockZ) {
        // https://github.com/Draradech/FlowerMap (CC0-1.0 license)
        Biome nms = world.<ServerLevel>getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getValue(Identifier.parse(biome.getKey()));
        if (nms == null) {
            return null;
        }
        List<Feature> flowers = this.getBoneMealFeatures(nms);
        if (flowers.isEmpty()) {
            return null;
        }
        SimpleBlockFeature flowerMap = (SimpleBlockFeature) flowers.getFirst();
        Block block = flowerMap.toPlace().value().getState(world.getLevel(), this.randomSource, new BlockPos(blockX, blockY, blockZ)).getBlock();
        return getBlockRegistry().get(BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    @Override
    protected void loadBlocks() {
        Set<Map.Entry<ResourceKey<Block>, Block>> entries = MinecraftServer.getServer().registryAccess().lookupOrThrow(Registries.BLOCK).entrySet();
        for (Map.Entry<ResourceKey<Block>, Block> entry : entries) {
            String id = entry.getKey().identifier().toString();
            int color = entry.getValue().defaultMapColor().col;
            getBlockRegistry().register(id, color);
        }
        getBlockRegistry().saveToDisk();
    }

    @Override
    protected void loadWorlds() {
        Bukkit.getWorlds().forEach(world -> getWorldRegistry().getOrDefault(world.getName(),
                () -> new BukkitWorld(((CraftWorld) world).getHandle(), world.getName())));
    }

    @Override
    protected void loadPlayers() {
        Bukkit.getOnlinePlayers().forEach(player -> {
            if (SchedulerUtil.isFolia() && !SchedulerUtil.isOwnedByCurrentRegion(player)) {
                SchedulerUtil.runEntityTask(this.plugin, player, () -> registerOnlinePlayer(player), null);
            } else {
                registerOnlinePlayer(player);
            }
        });
    }

    private void registerOnlinePlayer(org.bukkit.entity.Player player) {
        if (!isEnabled() || !player.isOnline()) {
            return;
        }
        UUID uuid = player.getUniqueId();
        getPlayerRegistry().getOrDefault(uuid, () -> new BukkitPlayer(this.plugin, player));
    }

    @Override
    public World cloneWorld(World world) {
        return new BukkitWorld(world.getLevel(), world.getName());
    }
}
