# Plan: core and DSL cleanup

Result of the review of `config/` and `project/`. Rule for every step: keep it simple, no new abstractions.
`./gradlew test` must be green after each step.

## Step 1: Bugs (one test each)

- [x] **`@SerialName` on animation enums**: crashes at load.
  - Use the serial name (`descriptor.getElementName(ordinal)`, as in `Properties.kt`) instead of `Enum.name` for the
    types, directions, frames and parsed images in `AnimationsBuilder.build` and `CategoryBuilder.animations`.
  - `Side.of` must then ignore the case, so that a direction with the serial name `down` is still found.
  - Image files are still matched by the Kotlin name (`idle_0.png` for `IDLE`).
- [x] **`@SerialName` on fields**: shapes are not shown, durations cannot be edited.
  - A `KProperty1` does not know its serial name, so do not support it. Fail when the project is built, with a message
    that names the class and field. Reuse the check of `fieldType` in `Properties.kt` for all fields of the DSL.
  - Mention this limit in the README.
- [x] **Loading**: one bad file must not stop the editor (`ConfigLoader.kt`, `ShapeRole.kt`).
  - Also catch `IOException` in `load()`.
  - Replace the cast in `items()` with a `require` that names the shape.
- [x] **Saving a new object into a missing folder** (`Save.kt`): create the parent folders first.
- [x] **Empty first animation** (`ConfigLoader.kt`): use the first frame of any animation as the sprite.
- [x] **DSL mistakes** (`ProjectDsl.kt`): `require` for
  - a group name that is used twice
  - a project without categories
  - `pixelsPerUnit` that is not greater than 0
  - a `badgeRole` that is not in `shapes(...)`

## Step 2: DSL and documentation

- [ ] `newObject`: explain which rule applies only once, on `newObject(file)`. The other three link to it.
- [ ] `animations`: show `folder(field)` and `image(field)` in the example, as the README does.
- [ ] Remove the `**Show:**`, `**Edit:**` and `**Required:**` prefixes.
- [ ] `options(field, choices)`: take a `List<String>`, as the lambda is called at build time anyway. Move it to the
  other public functions. **Breaking change** for users of `options`.
- [ ] README table: add `isGrid` and `badgeRole`, update `options`.

## Step 3: Simplifications

- [x] `SpriteFiles`: move it to `project`, share the instance of `KfgProject`, remove `ignoreLeadingZeros`.
- [x] `offerObjects`: remove it, use `newObject(file, images = "**") { }` in `TestGame.kt`.
- [x] `AnimationsBuilder.build`: remove the type parameter `V`.
- [x] Share the duplicated JSON helpers: `child` and the frame lookup (`Animations.kt`, `Edits.kt`), the shape items
  (`ShapeRole.kt`, `Edits.kt`).

## Step 4: Public API

- [ ] Turn on `explicitApi()` in `kfg-editor/build.gradle.kts` and make everything `internal` that a user does not need.

## Not planned

- Performance: an edit of an object with 200 frames takes about 0.4 ms, and the scan for new objects 62 ms for 2,000
  sprites.
