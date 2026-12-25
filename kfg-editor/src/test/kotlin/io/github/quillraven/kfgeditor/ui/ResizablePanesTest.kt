package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test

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
}
