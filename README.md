<h1>
  <img src="docs/logo.svg" alt="kfg-editor" width="800">
</h1>

A type-safe configuration editor for 2D pixel-art games, set up with a few lines of Kotlin.

You describe your game's config classes once and get a desktop editor made for them. Edit animations, draw collision,
hit and hurtboxes on top of your sprites, and change all other values in a property panel.

The editor saves JSON `.cfg`
files that your game reads with the very same classes. The **k** stands for Kotlin, **fg** for config.

![The slime demo](docs/slime.png)

This is the core of the code behind the editor in the screenshot:

```kotlin
// the config classes, which the game uses as well
enum class AnimationType { IDLE, WALK, ATTACK, CAST, HURT, DEATH }
enum class Direction { DOWN, LEFT, RIGHT, UP }
enum class Stat { HEALTH, REGENERATION, SPEED, DAMAGE }
enum class Item { GREEN_GOO, UNDEAD_GOO, HERB, BONE }

@Serializable
data class RectCfg(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
data class SizeCfg(val width: Float, val height: Float)

@Serializable
data class LootDrop(val item: Item, val chance: Float, val minCount: Int, val maxCount: Int)

@Serializable
data class KeyFrameCfg(
    val atlasKey: String,
    val frameIdx: Int,
    val duration: Float,
    val hurtboxes: List<RectCfg> = emptyList(),
    val hitboxes: List<RectCfg> = emptyList(),
)

@Serializable
data class SlimeCfg(
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val stats: Map<Stat, Float> = emptyMap(),
    val aggroRadius: Float = 4f,
    val loot: List<LootDrop> = emptyList(),
    val keyFrames: Map<AnimationType, Map<Direction, List<KeyFrameCfg>>> = emptyMap(),
)

// the editor
kfgProject("Slime demo", cfgDir, SPRITE_DIR, PIXELS_PER_UNIT) {
    val hurtbox = shape("Hurtbox", Color(0xff5fb4ff)) { rect(KeyFrameCfg::hurtboxes) }
    val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(KeyFrameCfg::hitboxes) }
    val collision = shape("Collision", Color(0xffffd166)) { rect(SlimeCfg::collisionBox) }

    category<SlimeCfg>("Slimes", "slime/*.cfg") {
        shapes(hurtbox, hitbox, collision)
        animations(SlimeCfg::keyFrames) {
            folder(SlimeCfg::atlasKey)
            image { "${it.atlasKey}_${it.frameIdx}" }
            duration(KeyFrameCfg::duration)
        }
        group("Combat") {
            keys(SlimeCfg::stats, Stat.HEALTH, Stat.REGENERATION, Stat.SPEED, Stat.DAMAGE)
            +SlimeCfg::aggroRadius
        }
        group("Loot") { +SlimeCfg::loot }
        group("Visual") { +SlimeCfg::atlasKey }
        size(SlimeCfg::size)
        check { cfg ->
            val isWrong = cfg.loot.any { it.minCount > it.maxCount }
            if (isWrong) "A loot has a larger minimum than maximum count" else null
        }
    }
}
```

The loot table needs no UI code: the editor builds the form from the fields of `LootDrop`, with a menu for the enum
`Item`. An object that breaks the rule in `check` is listed as a problem.

The "Props" tab, the derived sprite size and the creation of new objects and frames are left out here. See
[`SlimeEditor.kt`](demo/src/main/kotlin/io/github/quillraven/kfgeditor/demo/slime/SlimeEditor.kt) for the full code, or
[Use it in your game](#use-it-in-your-game) for a minimal example to start with.

## Try the demos

You need JDK 17 or newer to start Gradle. The JDK for the build is downloaded on its own.

```bash
./gradlew :demo:runSlime   # top-down: two slimes with four directions, two props
./gradlew :demo:runFox     # platformer: fox, enemies, items and props
```

The demos save into `demo/assets`, so `git checkout demo/assets` (or a fresh copy) resets your experiments.

![The fox demo](docs/fox.png)

## Features

- Type-safe: your Kotlin classes are the schema, and the compiler checks every field that the editor refers to
- Animations with a timeline, playback, onion skin and optional directions
- Rectangles, circles, ellipses and points for collision boxes, hitboxes, hurtboxes or your own kinds of shapes, drawn
  per frame or per object
- Property panels generated from your classes: numbers, texts, booleans, enums, maps and lists
- Customizable categories, shape colors, property groups, derived values and validation rules
- Undo/redo, copy and paste, search, new objects from sprites, light and dark theme
- Independent of any game engine: it knows your game only through your Kotlin code

## Use it in your game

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

        category<Hero>("Heroes", "hero.cfg") {
            shapes(hitbox, collision)
            animations(Hero::animations) {
                folder { "hero" }
                image(Frame::image)
                duration(Frame::duration)
            }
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

## The project description

| Call                                          | What it does                                                                                                                                        |
|:----------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------|
| `category<T>(name, files...)`                 | A tab for objects of the class `T`. `files` are glob patterns in the config folder; a file holds one object or a list.                              |
| `shape(name, color) { rect(...) }`            | A kind of shape, also `circle`, `ellipse` and `point`. A field of the frame class is drawn per frame. One shape can list fields of several classes. |
| `shapes(...)`                                 | The shapes that objects of a category can have.                                                                                                     |
| `animations(field) { }`                       | The animations in `Map<Type, List<Frame>>` or `Map<Type, Map<Direction, List<Frame>>>`, see [Animations](#animations).                              |
| `stillImage(field)`                           | The image of an object without animations.                                                                                                          |
| `objectName(field)`                           | The field with the name of an object in a file that holds several. You type it for a new object.                                                    |
| `objectName { }`                              | The same for a name that follows from other values, e.g. the image. It cannot be typed.                                                             |
| `group(name) { +T::field }`, `keys(map, ...)` | The order and grouping of properties. The rest is listed under "Other".                                                                             |
| `size(field)`                                 | The size of the object's image in config units, filled in by the editor.                                                                            |
| `hide(...)`                                   | Properties that are never shown.                                                                                                                    |
| `options(field, listOf(...))`                 | The choices of a text field or a list of texts.                                                                                                     |
| `derive { value, size -> }`                   | Values that follow from others, updated on save. `size` is the size of the object's image.                                                          |
| `check { value -> }`                          | A rule of your game; returns the problem or `null`.                                                                                                 |
| `newObject(file)`                             | Creates an animated object for a folder of images. `{name}` in `file` is what the user types.                                                       |
| `newObject(file, folders = ...)`              | The same, only for folders that match the pattern `folders`, e.g. `items/*`.                                                                        |
| `newObject(file, images)`                     | Creates an object for an image that matches the pattern `images`, e.g. `props/*`.                                                                   |
| `isGrid = true`                               | Lists the objects as a grid of large images by default.                                                                                             |
| `badgeRole = shape`                           | Marks the objects in the list that have this shape, one of `shapes(...)`.                                                                           |

Fields that the description refers to, like `T::field`, must not have a `@SerialName`. Enum entries can have one.

The demos in [`demo/src`](demo/src/main/kotlin/io/github/quillraven/kfgeditor/demo) use most of these.

## Animations

A frame is one image with a duration. Name the fields that hold them, and the editor reads and writes them:

```kotlin
animations(CharacterCfg::animations) {
    folder(CharacterCfg::atlasKey)  // the images of a character, e.g. sprite/fox/
    image(FrameCfg::image)          // the image of a frame, e.g. sprite/fox/run_0.png
    duration(FrameCfg::duration)    // in seconds
}
size(CharacterCfg::size)            // filled in from the image and pixelsPerUnit
newObject("character/{name}.cfg")   // a new character for a folder of images
```

`newObject` fills in `folder` and `size` (and the field of `objectName`), and creates every animation whose images follow
the naming rule `{type}_{frame}`: `run_0.png` and `run_1.png` become the animation `RUN`. The case does not matter.

### Required fields

A field of a config class without a default value is required and has a `*` in the property panel. While it is empty, it
is marked in red, listed as a problem, and nothing can be saved. This is how a new object starts, and also an object
whose file does not have the value, e.g. after you added a field to its class.

That works for texts, numbers, booleans and enums that are not hidden. Any other required field needs a default value if
the category uses `newObject(file)`, or a `newObject(file) { folder -> }` that sets it. A file without it is not loaded
and listed as a problem.

A frame class needs default values for all fields except the image and duration, so that the editor can add frames.

If a file name is built from several fields, say how to build it and how to take it apart:

```kotlin
image { "${it.atlasKey}_${it.frameIdx}" }  // frame to file name
newFrame { fileName -> ... }               // file name to frame, or null
```

`folder { }`, `stillImage { }` and `newObject(file) { folder -> }` work the same way for special cases.

### Several `newObject` rules

Each `newObject` call is a rule. The user picks an image, the rules are asked in the order in which they are written, and
the first one that can make an object from it is used. An image that no rule accepts is not offered.

| Rule                                        | Accepts                                                                  |
|---------------------------------------------|--------------------------------------------------------------------------|
| `newObject(file)`                           | The first image of a folder, so that an animation is offered once.       |
| `newObject(file, folders = ...)`            | The same, if the path of the folder matches `folders`.                   |
| `newObject(file) { folder -> }`             | The same as `newObject(file)`, unless the block returns `null`.          |
| `newObject(file, images)`                   | An image whose path matches `images`. `*` does not cross a `/`.          |
| `newObject(file, images) { image -> }`      | The same, unless the block returns `null`.                               |

For example, props that are a single image or a folder of frames:

```kotlin
newObject("props.cfg", images = "props/*") { image -> PropCfg(atlasKey = image) }  // props/tree
newObject("props.cfg") { folder ->                                                 // props/smoke/smoke_0
    if (folder.startsWith("props/")) PropCfg(atlasKey = folder) else null
}
```

There are three optional settings for `animations`: `types(...)` and `directions(...)` limit what the editor offers, and
`parseImage { }` is for files that are not named `{type}_{frame}` or `{type}_{direction}_{frame}`.

## Deleting objects

The trash button of an object in the list or grid, or **Delete…** in its context menu, removes it after a confirmation. Saving
removes it from its file; a file that held only this object is deleted. Images are kept, and `Ctrl+Z` brings the object
back.

## Keys

| Key                          | Action                     |
|:-----------------------------|:---------------------------|
| `Ctrl+S`                     | Save                       |
| `Ctrl+Z`, `Ctrl+Y`           | Undo, redo                 |
| `Ctrl+C`, `Ctrl+V`, `Delete` | Copy, paste, delete shapes |
| `Space`                      | Play or pause              |
| `Left`, `Right`              | Previous or next frame     |
| `Ctrl+0`                     | Reset the view             |
| `F11`                        | Fullscreen                 |

## Credits

The [MIT license](LICENSE) covers the code. It does **not** cover the third-party art:

- Slimes of the slime demo:
  [Free Slime Mobs Pixel Art Top-Down Sprite Pack](https://craftpix.net/freebies/free-slime-mobs-pixel-art-top-down-sprite-pack/)
  by CraftPix.net, free to use under the [CraftPix license](https://craftpix.net/file-licenses/).
- Rock and tree of the slime demo:
  [Main Character's Home Free Top-Down Pixel Art Asset](https://craftpix.net/freebies/main-characters-home-free-top-down-pixel-art-asset/)
  by CraftPix.net, free to use under the [CraftPix license](https://craftpix.net/file-licenses/).
- Fox demo sprites: [Sunny Land](https://ansimuz.itch.io/sunny-land-pixel-game-art) by Ansimuz (CC0), as used in
  [Foxventure](https://github.com/Quillraven/Foxventure).
