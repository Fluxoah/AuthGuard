package org.Fluxoah.gatekeeper.utils.scheduler

import org.bukkit.plugin.java.JavaPlugin

object Schedulers {

    @JvmStatic
    fun forPlugin(plugin: JavaPlugin): SchedulerAdapter =
            if (Detect.isFolia()) FoliaSchedulerAdapter(plugin) else BukkitSchedulerAdapter(plugin)
}
