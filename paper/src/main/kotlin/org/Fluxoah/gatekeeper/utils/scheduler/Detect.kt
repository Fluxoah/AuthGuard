package org.Fluxoah.gatekeeper.utils.scheduler

object Detect {

    private val FOLIA: Boolean = try {
        Class.forName("io.papermc.paper.threadedregions.RegionizedServer")
        true
    } catch (_: ClassNotFoundException) {
        false
    }

    fun isFolia(): Boolean = FOLIA
}
