package org.Fluxoah.gatekeeper.utils.scheduler

import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

class FoliaSchedulerAdapter(private val plugin: JavaPlugin) : SchedulerAdapter {

    private val globalScheduler: Any
    private val asyncScheduler: Any
    private val regionScheduler: Any

    private val globalRun: Method
    private val globalRunDelayed: Method
    private val globalRunAtFixedRate: Method
    private val globalExecute: Method

    private val regionExecute: Method

    private val asyncRunNow: Method
    private val asyncRunAtFixedRate: Method
    private val asyncRunAtFixedRateConsumer: Boolean

    private val playerGetScheduler: Method
    private val entityRunAtFixedRate: Method

    private val scheduledTaskCancel: Method

    init {
        try {
            val server = plugin.server
            val serverClass = server.javaClass

            globalScheduler = serverClass.getMethod("getGlobalRegionScheduler").invoke(server)
            asyncScheduler = serverClass.getMethod("getAsyncScheduler").invoke(server)
            regionScheduler = serverClass.getMethod("getRegionScheduler").invoke(server)

            val globalCls = globalScheduler.javaClass
            globalExecute = firstMethod(
                    globalCls, "execute",
                    params(Plugin::class.java, Runnable::class.java)
            )
            globalRun = firstMethod(
                    globalCls, "run",
                    params(Plugin::class.java, Consumer::class.java),
                    params(Plugin::class.java, Runnable::class.java)
            )
            globalRunDelayed = firstMethod(
                    globalCls, "runDelayed",
                    params(Plugin::class.java, Consumer::class.java, Long::class.javaPrimitiveType!!),
                    params(Plugin::class.java, Runnable::class.java, Long::class.javaPrimitiveType!!)
            )
            globalRunAtFixedRate = firstMethod(
                    globalCls, "runAtFixedRate",
                    params(Plugin::class.java, Consumer::class.java, Long::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!),
                    params(Plugin::class.java, Runnable::class.java, Long::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!)
            )

            val regionCls = regionScheduler.javaClass
            regionExecute = firstMethod(
                    regionCls, "execute",
                    params(Plugin::class.java, Location::class.java, Runnable::class.java),
                    params(Plugin::class.java, org.bukkit.World::class.java, Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!, Runnable::class.java)
            )

            val asyncCls = asyncScheduler.javaClass
            asyncRunNow = firstMethod(
                    asyncCls, "runNow",
                    params(Plugin::class.java, Consumer::class.java),
                    params(Plugin::class.java, Runnable::class.java)
            )

            asyncRunAtFixedRate = firstMethod(
                    asyncCls, "runAtFixedRate",
                    params(Plugin::class.java, Consumer::class.java, Long::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!, TimeUnit::class.java),
                    params(Plugin::class.java, Runnable::class.java, Long::class.javaPrimitiveType!!, TimeUnit::class.java, Long::class.javaPrimitiveType!!, TimeUnit::class.java)
            )
            asyncRunAtFixedRateConsumer = asyncRunAtFixedRate.parameterTypes[1] != Runnable::class.java

            playerGetScheduler = Player::class.java.getMethod("getScheduler")
            val entitySchedulerCls = Class.forName("$SCHEDULER_PACKAGE.EntityScheduler")
            entityRunAtFixedRate = firstMethod(
                    entitySchedulerCls, "runAtFixedRate",
                    params(Plugin::class.java, Consumer::class.java, Runnable::class.java, Long::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!),
                    params(Plugin::class.java, Runnable::class.java, Runnable::class.java, Long::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!)
            )

            scheduledTaskCancel = Class.forName("$SCHEDULER_PACKAGE.ScheduledTask").getMethod("cancel")
        } catch (ex: Exception) {
            throw IllegalStateException("Failed to initialise the Folia scheduler adapter", ex)
        }
    }

    private fun params(vararg types: Class<*>): Array<Class<*>> = arrayOf(*types)

    private fun taskArg(method: Method, task: Runnable): Any {
        val paramType = method.parameterTypes[1]
        return if (paramType == Runnable::class.java) task else Consumer<Any> { task.run() }
    }

    private fun firstMethod(type: Class<*>, name: String, vararg candidates: Array<Class<*>>): Method {
        for (candidate in candidates) {
            try {
                return type.getMethod(name, *candidate)
            } catch (_: NoSuchMethodException) {
                // Try the next signature.
            }
        }
        throw NoSuchMethodException("${type.name}.$name")
    }

    override fun isFolia(): Boolean = true

    override fun runGlobal(task: Runnable) {
        try {
            globalExecute.invoke(globalScheduler, plugin, task)
        } catch (ex: IllegalAccessException) {
            throw RuntimeException("Failed to schedule global task", ex)
        } catch (ex: InvocationTargetException) {
            throw RuntimeException("Failed to schedule global task", ex)
        }
    }

    override fun runAsync(task: Runnable) {
        try {
            asyncRunNow.invoke(asyncScheduler, plugin, taskArg(asyncRunNow, task))
        } catch (ex: IllegalAccessException) {
            throw RuntimeException("Failed to schedule async task", ex)
        } catch (ex: InvocationTargetException) {
            throw RuntimeException("Failed to schedule async task", ex)
        }
    }

    override fun runAt(location: Location, task: Runnable) {
        try {
            if (regionExecute.parameterTypes[1] == Location::class.java) {
                regionExecute.invoke(regionScheduler, plugin, location, task)
            } else {
                regionExecute.invoke(
                        regionScheduler, plugin, location.world,
                        location.blockX shr 4, location.blockZ shr 4, task
                )
            }
        } catch (ex: IllegalAccessException) {
            throw RuntimeException("Failed to schedule region task", ex)
        } catch (ex: InvocationTargetException) {
            throw RuntimeException("Failed to schedule region task", ex)
        }
    }

    override fun runGlobalLater(task: Runnable, delayTicks: Long): Task {
        val arg = taskArg(globalRunDelayed, task)
        return wrapInvoke { globalRunDelayed.invoke(globalScheduler, plugin, arg, delayTicks) }
    }

    override fun runGlobalTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task {
        val arg = taskArg(globalRunAtFixedRate, task)
        return wrapInvoke { globalRunAtFixedRate.invoke(globalScheduler, plugin, arg, delayTicks, periodTicks) }
    }

    override fun runAsyncTimer(task: Runnable, delayTicks: Long, periodTicks: Long): Task {
        val delayMilliseconds = delayTicks * 50L
        val periodMilliseconds = periodTicks * 50L
        val arg = taskArg(asyncRunAtFixedRate, task)
        return wrapInvoke {
            if (asyncRunAtFixedRateConsumer) {
                asyncRunAtFixedRate.invoke(
                        asyncScheduler, plugin, arg,
                        delayMilliseconds, periodMilliseconds, TimeUnit.MILLISECONDS
                )
            } else {
                asyncRunAtFixedRate.invoke(
                        asyncScheduler, plugin, arg,
                        delayMilliseconds, TimeUnit.MILLISECONDS, periodMilliseconds, TimeUnit.MILLISECONDS
                )
            }
        }
    }

    override fun runEntityTimer(
            player: Player,
            action: Consumer<Task>,
            delayTicks: Long,
            periodTicks: Long
    ): Task {
        try {
            val entityScheduler = playerGetScheduler.invoke(player)
            val onTick = Consumer<Any> { scheduledTask ->
                val wrapper = ScheduledTaskWrapper(scheduledTask, scheduledTaskCancel)
                action.accept(wrapper)
            }
            val retired = Runnable { }
            val scheduledTask = entityRunAtFixedRate.invoke(
                    entityScheduler, plugin, onTick, retired, delayTicks, periodTicks
            ) ?: throw IllegalStateException("EntityScheduler returned no task")
            return ScheduledTaskWrapper(scheduledTask, scheduledTaskCancel)
        } catch (ex: IllegalAccessException) {
            throw RuntimeException("Failed to schedule entity task", ex)
        } catch (ex: InvocationTargetException) {
            throw RuntimeException("Failed to schedule entity task", ex)
        }
    }

    private fun wrapInvoke(supplier: () -> Any?): Task {
        try {
            val scheduledTask = supplier() ?: throw IllegalStateException("Scheduler returned no task")
            return ScheduledTaskWrapper(scheduledTask, scheduledTaskCancel)
        } catch (ex: InvocationTargetException) {
            throw RuntimeException("Failed to schedule task", ex)
        } catch (ex: IllegalAccessException) {
            throw RuntimeException("Failed to schedule task", ex)
        }
    }

    private class ScheduledTaskWrapper(
            private val delegate: Any,
            private val cancelMethod: Method
    ) : Task {
        override fun cancel() {
            try {
                cancelMethod.invoke(delegate)
            } catch (ex: IllegalAccessException) {
                throw RuntimeException("Failed to cancel scheduled task", ex)
            } catch (ex: InvocationTargetException) {
                throw RuntimeException("Failed to cancel scheduled task", ex)
            }
        }
    }

    private companion object {
        private const val SCHEDULER_PACKAGE = "io.papermc.paper.threadedregions.scheduler"
    }
}
