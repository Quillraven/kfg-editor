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
    val file: String,
    val duration: Float,
    val hurtboxes: List<RectCfg> = emptyList(),
    val hitboxes: List<RectCfg> = emptyList(),
)

@Serializable
data class SlimeCfg(
    val imagePath: String,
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

    category<SlimeCfg>(name = "Slimes", cfgFiles = "slime/*.cfg") {
        imagePath(SlimeCfg::imagePath)
        size(SlimeCfg::size)
        animations(SlimeCfg::keyFrames) {
            image { it.file.removeSuffix(".png") }
            duration(KeyFrameCfg::duration)
            newFrame { fileName -> KeyFrameCfg("$fileName.png", duration = 0.1f) }
        }

        shapes(hurtbox, hitbox, collision)

        group("Combat") {
            keys(SlimeCfg::stats, Stat.HEALTH, Stat.REGENERATION, Stat.SPEED, Stat.DAMAGE)
            +SlimeCfg::aggroRadius
        }
        group("Loot") { +SlimeCfg::loot }
        hide(SlimeCfg::imagePath)

        check { cfg, problems ->
            cfg.loot.filter { it.minCount > it.maxCount }
                .forEach { problems += "Loot ${it.item} has a larger minimum than maximum count" }
        }
    }
}
```

The loot table needs no UI code: the editor builds the form from the fields of `LootDrop`, with a menu for the enum
`Item`. An object that breaks the rule in `check` is listed as a problem.

The "Props" tab, the derived values and the creation of new objects and frames are left out here. See
[`SlimeEditor.kt`](demo/src/main/kotlin/io/github/quillraven/kfgeditor/demo/slime/SlimeEditor.kt) for the full code, or
[Getting started](https://github.com/Quillraven/kfg-editor/wiki/Getting-Started) for a minimal example to start with.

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
implementation("io.github.quillraven:kfg-editor:0.3.0")
```

[Getting started](https://github.com/Quillraven/kfg-editor/wiki/Getting-Started) shows the whole setup with a minimal example.

## Documentation

The [wiki](https://github.com/Quillraven/kfg-editor/wiki) has the full documentation:

- [Getting started](https://github.com/Quillraven/kfg-editor/wiki/Getting-Started): add the editor to your game, step by step
- [Project description](https://github.com/Quillraven/kfg-editor/wiki/Project-Description): every call that describes your config classes
- [Animations](https://github.com/Quillraven/kfg-editor/wiki/Animations): frames, images, durations and directions
- [Objects](https://github.com/Quillraven/kfg-editor/wiki/Objects): create objects, switch their image, required fields, delete objects
- [Using the editor](https://github.com/Quillraven/kfg-editor/wiki/Using-the-Editor): menus, keys and mouse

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
