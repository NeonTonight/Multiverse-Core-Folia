package org.mvplugins.multiverse.core.utils;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import jakarta.inject.Inject;
import org.bukkit.Location;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jvnet.hk2.annotations.Service;
import org.mvplugins.multiverse.core.MultiverseCore;

import java.util.concurrent.TimeUnit;

/**
 * Central owner-aware scheduling facade for Paper/Folia.
 */
@Service
public final class MultiverseScheduler {

    private final MultiverseCore plugin;

    @Inject
    MultiverseScheduler(@NotNull MultiverseCore plugin) {
        this.plugin = plugin;
    }

    public void runGlobal(@NotNull Runnable runnable) {
        plugin.getServer().getGlobalRegionScheduler().execute(plugin, runnable);
    }

    public @NotNull ScheduledTask runGlobalLater(@NotNull Runnable runnable, long delayTicks) {
        return plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, ignored -> runnable.run(), delayTicks);
    }

    public @NotNull ScheduledTask runAsync(@NotNull Runnable runnable) {
        return plugin.getServer().getAsyncScheduler().runNow(plugin, ignored -> runnable.run());
    }

    public @NotNull ScheduledTask runAsyncLater(@NotNull Runnable runnable, long delay, @NotNull TimeUnit unit) {
        return plugin.getServer().getAsyncScheduler().runDelayed(plugin, ignored -> runnable.run(), delay, unit);
    }

    public boolean runEntity(@NotNull Entity entity, @NotNull Runnable runnable) {
        return entity.getScheduler().execute(plugin, runnable, null, 1L);
    }

    public @NotNull ScheduledTask runEntityLater(@NotNull Entity entity, @NotNull Runnable runnable, long delayTicks) {
        return entity.getScheduler().runDelayed(plugin, ignored -> runnable.run(), null, delayTicks);
    }

    public void runRegion(@NotNull Location location, @NotNull Runnable runnable) {
        plugin.getServer().getRegionScheduler().execute(plugin, location, runnable);
    }

    public @NotNull ScheduledTask runRegionLater(@NotNull Location location, @NotNull Runnable runnable, long delayTicks) {
        return plugin.getServer().getRegionScheduler().runDelayed(plugin, location, ignored -> runnable.run(), delayTicks);
    }

    public void runSender(@NotNull CommandSender sender, @NotNull Runnable runnable) {
        if (sender instanceof Entity entity) {
            runEntity(entity, runnable);
            return;
        }
        if (sender instanceof BlockCommandSender blockCommandSender) {
            runRegion(blockCommandSender.getBlock().getLocation(), runnable);
            return;
        }
        runGlobal(runnable);
    }

    public @NotNull ScheduledTask runSenderLater(
            @NotNull CommandSender sender,
            @NotNull Runnable runnable,
            long delayTicks) {
        if (sender instanceof Entity entity) {
            return runEntityLater(entity, runnable, delayTicks);
        }
        if (sender instanceof BlockCommandSender blockCommandSender) {
            return runRegionLater(blockCommandSender.getBlock().getLocation(), runnable, delayTicks);
        }
        return runGlobalLater(runnable, delayTicks);
    }
}
