package net.pl3x.map.bukkit.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.pl3x.map.core.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class SchedulerUtil {
    private static final boolean IS_FOLIA = detectFolia();

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public static boolean isFolia() {
        return IS_FOLIA;
    }

    public static boolean isOwnedByCurrentRegion(Entity entity) {
        if (IS_FOLIA) {
            return FoliaScheduler.isOwnedByCurrentRegion(entity);
        }
        return Bukkit.isPrimaryThread();
    }

    public static void runTaskTimer(Plugin plugin, Scheduler scheduler, BukkitScheduler bukkitScheduler) {
        runTaskTimer(plugin, scheduler::tick, bukkitScheduler, 20L, 1L);
    }

    public static Runnable runTaskTimer(Plugin plugin, Runnable task, BukkitScheduler bukkitScheduler, long delayTicks, long periodTicks) {
        if (IS_FOLIA) {
            return FoliaScheduler.runGlobalTaskTimer(plugin, task, delayTicks, periodTicks);
        }
        BukkitTask bukkitTask = bukkitScheduler.runTaskTimer(plugin, task, delayTicks, periodTicks);
        return bukkitTask::cancel;
    }

    public static @Nullable Runnable runEntityTaskTimer(Plugin plugin, Entity entity, Runnable task, @Nullable Runnable retired, long delayTicks, long periodTicks) {
        if (!plugin.isEnabled()) {
            return null;
        }
        if (IS_FOLIA) {
            return FoliaScheduler.runEntityTaskTimer(plugin, entity, task, retired, delayTicks, periodTicks);
        }
        BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, periodTicks);
        return bukkitTask::cancel;
    }

    public static boolean runEntityTask(Plugin plugin, Entity entity, Runnable task, @Nullable Runnable retired) {
        if (!plugin.isEnabled()) {
            return false;
        }
        if (IS_FOLIA) {
            return FoliaScheduler.runEntityTask(plugin, entity, task, retired);
        }
        Bukkit.getScheduler().runTask(plugin, task);
        return true;
    }

    private static final class FoliaScheduler {
        private static boolean isOwnedByCurrentRegion(Entity entity) {
            return Bukkit.isOwnedByCurrentRegion(entity);
        }

        private static Runnable runGlobalTaskTimer(Plugin plugin, Runnable task, long delayTicks, long periodTicks) {
            ScheduledTask scheduled = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                    plugin,
                    ignored -> task.run(),
                    delayTicks,
                    periodTicks
            );
            return scheduled::cancel;
        }

        private static @Nullable Runnable runEntityTaskTimer(Plugin plugin, Entity entity, Runnable task, @Nullable Runnable retired, long delayTicks, long periodTicks) {
            ScheduledTask scheduled = entity.getScheduler().runAtFixedRate(
                    plugin,
                    ignored -> task.run(),
                    retired,
                    delayTicks,
                    periodTicks
            );
            return scheduled == null ? null : scheduled::cancel;
        }

        private static boolean runEntityTask(Plugin plugin, Entity entity, Runnable task, @Nullable Runnable retired) {
            return entity.getScheduler().run(plugin, ignored -> task.run(), retired) != null;
        }
    }
}
