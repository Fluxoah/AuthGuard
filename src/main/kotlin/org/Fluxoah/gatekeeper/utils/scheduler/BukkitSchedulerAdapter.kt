package org.Fluxoah.gatekeeper.utils.scheduler

import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.util.function.Consumer

class BukkitSchedulerAdapter(private val plugin: JavaPlugin) : SchedulerAdapter {

    private val scheduler = plugin.server.scheduler

    override fun isFolia(): Boolean = false

    override fun runGlobal(task: Runnable) {
        // Always schedule on Bukkit-family servers. Running immediately inside
        // BlockBreakEvent can cause 1.20.x block changes to be reverted.
        scheduler.runTask(plugin, task)
    }

    override fun runAsync(task: Runnable) {
        scheduler.runTaskAsynchronously(plugin, task)
    }

    override fun runAt(location: Location, task: Runnable) {
        // Always schedule on the main thread tick for Bukkit/Paper/Spigot/Purpur.
        scheduler.runTask(plugin, task)
    }

    override fun runGlobalLater(task: Runnable, delayTicks: Long): Task =
            BukkitTaskWrapper(scheduler.runTaskLater(plugin, task, delayTicks))

    override fun runGlobalTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task =
            BukkitTaskWrapper(scheduler.runTaskTimer(plugin, task, delayTicks, periodTicks))

    override fun runAsyncTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task =
            BukkitTaskWrapper(scheduler.runTaskTimerAsynchronously(plugin, task, delayTicks, periodTicks))

    override fun runEntityTimer(
            player: Player,
            action: Consumer<Task>,
            delayTicks: Long,
            periodTicks: Long
    ): Task {
        val self = arrayOfNulls<Task>(1)
        val bukkitTask = scheduler.runTaskTimer(plugin, Runnable {
            self[0]?.let(action::accept)
        }, delayTicks, periodTicks)
        val wrapper = BukkitTaskWrapper(bukkitTask)
        self[0] = wrapper
        return wrapper
    }

    private class BukkitTaskWrapper(private val delegate: BukkitTask) : Task {
        override fun cancel() {
            delegate.cancel()
        }
    }
}
