package org.Fluxoah.gatekeeper.utils.scheduler

import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.function.Consumer

interface SchedulerAdapter {

    fun isFolia(): Boolean

    fun runGlobal(task: Runnable)

    fun runAsync(task: Runnable)

    /**
     * Runs the task on the thread that owns the given location. On Bukkit this
     * is the main thread; on Folia it is the owning region thread.
     */
    fun runAt(location: Location, task: Runnable)

    fun runGlobalLater(task: Runnable, delayTicks: Long): Task

    fun runGlobalTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task

    fun runAsyncTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task

    fun runEntityTimer(player: Player, action: Consumer<Task>, delayTicks: Long, periodTicks: Long): Task
}
