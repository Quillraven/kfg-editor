package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPainter
import javax.imageio.ImageIO

private const val DEFAULT_ICON = "io/github/quillraven/kfgeditor/default_icon.png"

/** The image of the resource [name] as window icon, or the one of the editor if there is no [name]. */
internal fun windowIcon(name: String?): Painter {
    val resource = name ?: DEFAULT_ICON
    val url = requireNotNull(Thread.currentThread().contextClassLoader.getResource(resource)) {
        "Icon \"$resource\" not found in the resources"
    }
    return requireNotNull(ImageIO.read(url)) { "Icon \"$resource\" is not an image" }.toPainter()
}
