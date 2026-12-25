package io.github.quillraven.kfgeditor.demo

import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.config.save
import io.github.quillraven.kfgeditor.demo.fox.foxProject
import io.github.quillraven.kfgeditor.demo.slime.slimeProject
import io.github.quillraven.kfgeditor.project.KfgProject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DemoConfigTest {
    @Test
    fun `slime configs load and save unchanged`() = assertStableConfigs(slimeProject())

    @Test
    fun `fox configs load and save unchanged`() = assertStableConfigs(foxProject())

    /**
     * Saving also derives values like sizes, so this fails for a committed config with outdated ones. Saving writes such
     * a file, which is restored afterwards.
     */
    private fun assertStableConfigs(project: KfgProject) {
        val before = contents(project.cfgDir)
        try {
            val loaded = project.load()
            loaded.save()

            assertEquals(emptyList(), loaded.problems)
            assertTrue(loaded.objects.isNotEmpty())
            assertEquals(before, contents(project.cfgDir))
        } finally {
            val after = contents(project.cfgDir)
            before.filter { [path, text] -> after[path] != text }
                .forEach { [path, text] -> project.cfgDir.resolve(path).writeText(text) }
        }
    }

    private fun contents(dir: File): Map<String, String> = dir.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(dir).invariantSeparatorsPath to it.readText() }
}
