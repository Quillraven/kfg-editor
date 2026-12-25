package io.github.quillraven.kfgeditor.project

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.ui.EditorState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Serializable
private enum class Act {
    @SerialName("idle")
    IDLE,

    @SerialName("run")
    RUN,
}

@Serializable
private enum class View {
    @SerialName("down")
    DOWN,

    @SerialName("up")
    UP,
}

@Serializable
private data class Dot(val x: Float, val y: Float)

@Serializable
private data class Pic(val image: String, val time: Float, val dots: List<Dot> = emptyList())

@Serializable
private data class Flat(val acts: Map<Act, List<Pic>> = emptyMap())

@Serializable
private data class Directed(val acts: Map<Act, Map<View, List<Pic>>> = emptyMap())

@Serializable
private data class RenamedPic(
    @SerialName("i") val image: String,
    @SerialName("t") val time: Float,
    @SerialName("d") val dots: List<Dot> = emptyList(),
    val plainImage: String = "",
    val plainTime: Float = 0f,
)

@Serializable
private data class Renamed(
    @SerialName("n") val text: String = "",
    @SerialName("a") val acts: Map<Act, List<Pic>> = emptyMap(),
    val plainActs: Map<Act, List<RenamedPic>> = emptyMap(),
)

class SerialNameTest {
    private val dir = createTempDirectory("kfg-serial").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun project(build: KfgProjectBuilder.() -> Unit) =
        kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f, build)

    @Test
    fun `animation types with a serial name are read, edited and created from images`() {
        dir.resolve("a.cfg").writeText(
            """{ "acts": { "idle": [{ "image": "idle_0", "time": 0.1, "dots": [{ "x": 1, "y": 2 }] }] } }""",
        )
        dir.resolve("run_0.png").createNewFile()
        val project = project {
            val dot = shape("Dot", Color.Red) { point(Pic::dots) }
            category<Flat>("Flat", "*.cfg") {
                shapes(dot)
                animations(Flat::acts) {
                    image(Pic::image)
                    duration(Pic::time)
                }
            }
        }
        val state = EditorState(project, project.load())

        assertEquals("idle", state.animation)
        assertEquals(1, state.shapes.size)
        state.editing.setFrameMillis(200)
        state.editing.createFromImages("run")

        assertTrue(state.editing.save())
        val animations = project.load().objects.single().animations
        assertEquals(listOf("idle", "run"), animations.keys.toList())
        assertEquals(200, animations.getValue("idle").values.single().single().millis)
    }

    @Test
    fun `directions with a serial name are read and start with the front view`() {
        val frames = """[{ "image": "a", "time": 0.1 }]"""
        dir.resolve("a.cfg").writeText("""{ "acts": { "idle": { "up": $frames, "down": $frames } } }""")
        val project = project {
            category<Directed>("Directed", "*.cfg") {
                animations(Directed::acts) {
                    image(Pic::image)
                    duration(Pic::time)
                    directions(View.UP, View.DOWN)
                }
            }
        }
        val state = EditorState(project, project.load())

        assertEquals("down", state.direction)
        assertEquals(1, state.frames.size)
    }

    @Test
    fun `a field with another serial name is rejected`() {
        fun rejects(field: String, build: KfgProjectBuilder.() -> Unit) {
            val error = assertFailsWith<IllegalArgumentException>(field) { project(build) }
            assertContains(error.message.orEmpty(), "'$field'")
        }

        fun rejectsInCategory(field: String, build: CategoryBuilder<Renamed>.() -> Unit) =
            rejects(field) { category<Renamed>("Renamed", "*.cfg", build = build) }

        rejects("dots") { shape("Dot", Color.Red) { point(RenamedPic::dots) } }
        rejectsInCategory("text") { objectName(Renamed::text) }
        rejectsInCategory("text") { stillImage(Renamed::text) }
        rejectsInCategory("text") { options(Renamed::text) { listOf("a") } }
        rejectsInCategory("acts") {
            animations(Renamed::acts) {
                image(Pic::image)
                duration(Pic::time)
            }
        }
        rejectsInCategory("text") {
            animations(Renamed::plainActs) {
                folder(Renamed::text)
                image(RenamedPic::plainImage)
                duration(RenamedPic::plainTime)
            }
        }
        rejectsInCategory("image") {
            animations(Renamed::plainActs) {
                image(RenamedPic::image)
                duration(RenamedPic::plainTime)
            }
        }
        rejectsInCategory("time") {
            animations(Renamed::plainActs) {
                image(RenamedPic::plainImage)
                duration(RenamedPic::time)
            }
        }
    }
}
