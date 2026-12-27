package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ResizablePanesTest {
    @Test
    fun `a divider resizes its pane down to a minimum`() = runDesktopComposeUiTest(width = 1400, height = 400) {
        setContent {
            EditorTheme(isDark = true) {
                ResizablePanes(
                    leftPane = { Box(it.testTag("left")) },
                    center = { Box(it) },
                    rightPane = { Box(it.testTag("right")) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // the dividers are 5 wide and next to the panes, which are 280 and 340 wide at first
        fun drag(from: Float, to: Float) = onRoot().performMouseInput {
            moveTo(Offset(from, 200f))
            press()
            moveTo(Offset((from + to) / 2, 200f))
            moveTo(Offset(to, 200f))
            release()
        }

        drag(from = 282f, to = 100f)
        onNodeWithTag("left").assertWidthIsEqualTo(260.dp)
        drag(from = 1400f - 340f - 3f, to = 1300f)
        onNodeWithTag("right").assertWidthIsEqualTo(260.dp)
    }

    @Test
    fun `resizing a pane does not recompose the panes`() = runDesktopComposeUiTest(width = 1400, height = 400) {
        val compositions = mutableMapOf<String, Int>()

        @Composable
        fun Pane(name: String, modifier: Modifier) {
            SideEffect { compositions.merge(name, 1, Int::plus) }
            Box(modifier.testTag(name))
        }
        setContent {
            EditorTheme(isDark = true) {
                ResizablePanes(
                    leftPane = { Pane("left", it) },
                    center = { Pane("center", it) },
                    rightPane = { Pane("right", it) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        waitForIdle()
        val before = compositions.toMap()

        onRoot().performMouseInput {
            moveTo(Offset(282f, 200f))
            press()
            repeat(20) { moveBy(Offset(5f, 0f)) }
            release()
        }

        onNodeWithTag("left").assertWidthIsAtLeast(360.dp)
        assertEquals(before, compositions)
    }
}
