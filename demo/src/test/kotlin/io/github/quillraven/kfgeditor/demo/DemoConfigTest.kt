package io.github.quillraven.kfgeditor.demo

import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.config.save
import io.github.quillraven.kfgeditor.demo.fox.foxProject
import io.github.quillraven.kfgeditor.demo.slime.slimeProject
import io.github.quillraven.kfgeditor.project.KfgProject
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DemoConfigTest {
    @Test
    fun `slime configs load and save unchanged`() = assertStableConfigs("assets/slime/cfg", ::slimeProject)

    @Test
    fun `fox configs load and save unchanged`() = assertStableConfigs("assets/fox/cfg", ::foxProject)

    /** Saving also derives values like sizes, so this fails for a committed config with outdated ones. */
    private fun assertStableConfigs(cfgDir: String, project: (String) -> KfgProject) {
        val copy = createTempDirectory("kfg-demo").toFile()
        try {
            File(cfgDir).copyRecursively(copy)

            val loaded = project(copy.path).load()
            loaded.save()

            assertEquals(emptyList(), loaded.problems)
            assertTrue(loaded.objects.isNotEmpty())
            assertEquals(contents(File(cfgDir)), contents(copy))
        } finally {
            copy.deleteRecursively()
        }
    }

    private fun contents(dir: File): Map<String, String> = dir.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(dir).invariantSeparatorsPath to it.readText() }
}
