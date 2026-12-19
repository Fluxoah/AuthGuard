package org.Fluxoah.gatekeeper

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class FastLoginIntegrationTest {

    private fun readResource(name: String): String {
        val stream = javaClass.classLoader.getResourceAsStream(name)
            ?: error("Missing resource: $name")
        return stream.bufferedReader().use { it.readText() }
    }

    private fun readSource(relativeFromPaperModule: String): String {
        val candidates = listOf(
            File(relativeFromPaperModule),
            File("paper/$relativeFromPaperModule"),
            File("../$relativeFromPaperModule")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Missing source file: $relativeFromPaperModule")
        return file.readText()
    }

    @Test
    fun fastLoginIntegrationIsReflectionOnly() {
        val source = readSource("src/main/kotlin/org/Fluxoah/gatekeeper/integration/FastLoginIntegration.kt")
        assertTrue(!source.contains("import com.github.games647.fastlogin"), "FastLogin integration must not require FastLogin classes at compile time")
        assertTrue(source.contains("BukkitFastLoginAutoLoginEvent"))
        assertTrue(source.contains("markAuthenticatedExternal"))
    }

    @Test
    fun configAndPluginMetadataExposeFastLoginHook() {
        val config = readResource("config.yml")
        val pluginYml = readResource("plugin.yml")
        val messages = readResource("messages.yml")

        assertTrue(config.contains("integrations:"))
        assertTrue(config.contains("auto-login: true"))
        assertTrue(pluginYml.contains("FastLogin"))
        assertTrue(messages.contains("fastlogin-auto"))
    }
}
