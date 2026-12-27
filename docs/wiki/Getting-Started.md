kfg-editor is a normal library on Maven Central:

```kotlin
implementation("io.github.quillraven:kfg-editor:0.1.0")
```

The editor is best kept in its own Gradle module, so that your game does not ship with it. The example uses this layout:

```text
mygame/
  assets/cfg/hero.cfg
  assets/sprite/hero/idle_0.png
  editor/            <- new Gradle module
```

**1. Add the module** in `settings.gradle.kts`. Compose, which draws the editor, also needs Google's repository:

```kotlin
include(":editor")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}
```

**2. Create `editor/build.gradle.kts`** with the dependency. Leave out the plugin versions if your build already
declares them:

```kotlin
plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
}

dependencies {
    implementation("io.github.quillraven:kfg-editor:0.1.0")
}

tasks.register<JavaExec>("run") {
    mainClass.set("MyEditorKt")
    classpath = sourceSets.main.get().runtimeClasspath
}
```

**3. Describe your config** in `editor/src/main/kotlin/MyEditor.kt`. In a real game, put the classes into the module
that your game and your editor share.

```kotlin
import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor
import kotlinx.serialization.Serializable

enum class AnimationType { IDLE }

@Serializable
data class Box(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
data class Frame(val image: String, val duration: Float, val hitboxes: List<Box> = emptyList())

@Serializable
data class Hero(val life: Int = 1, val collisionBox: Box? = null, val animations: Map<AnimationType, List<Frame>>)

fun main() {
    val project = kfgProject("My game", cfgDir = "../assets/cfg", spriteDir = "../assets/sprite", pixelsPerUnit = 16f) {
        val hitbox = shape("Hitbox", Color.Red) { rect(Frame::hitboxes) }
        val collision = shape("Collision", Color.Yellow) { rect(Hero::collisionBox) }

        category<Hero>(name = "Heroes", cfgFiles = "hero.cfg") {
            imagePath { "hero" }
            animations(Hero::animations) {
                image(Frame::image)
                duration(Frame::duration)
            }

            shapes(hitbox, collision)

            group("General") { +Hero::life }
        }
    }

    runKfgEditor(project)
}
```

**4. Add `assets/cfg/hero.cfg`** and at least the image `assets/sprite/hero/idle_0.png`:

```json
{ "animations": { "IDLE": [{ "image": "idle_0", "duration": 0.1 }] } }
```

**5. Run it** with `./gradlew :editor:run`. `Ctrl+S` saves.

`runKfgEditor` also takes an optional `icon`: the name of an image in your resources, e.g. `my_icon.png` for
`src/main/resources/my_icon.png`, preferably square and at least 128x128 pixels. The editor remembers the window, theme
and other view settings between starts.

Next: [Project description](Project-Description)
