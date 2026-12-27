| Call                                          | What it does                                                                                                                                        |
|:----------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------|
| `category<T>(name, cfgFiles)`                 | A tab for objects of the class `T`. `cfgFiles` is a glob pattern: `*.cfg` for a file per object, `items.cfg` for a list.                               |
| `category<T>(name, cfgFiles, newFrom)`        | The same with a button for new objects. `newFrom` is a pattern for the images they start from, see [New objects](Objects#new-objects).                     |
| `shape(name, color) { rect(...) }`            | A kind of shape, also `circle`, `ellipse` and `point`. A field of the frame class is drawn per frame. One shape can list fields of several classes. |
| `shapes(...)`                                 | The shapes that objects of a category can have.                                                                                                     |
| `animations(field) { }`                       | The animations in `Map<Type, List<Frame>>` or `Map<Type, Map<Direction, List<Frame>>>`, see [Animations](Animations).                              |
| `imagePath(field)`                            | The path of the object's images: a folder for an object with animations, a single image for one without.                                            |
| `objectName(field)`                           | The field with the name of an object in a file that holds several. You type it for a new object.                                                    |
| `objectName { }`                              | The same for a name that follows from other values, e.g. the image. It cannot be typed.                                                             |
| `group(name) { +T::field }`, `keys(map, ...)` | The order and grouping of properties. The rest is listed under "Other".                                                                             |
| `size(field)`                                 | The size of the object's image in config units, filled in by the editor.                                                                            |
| `hide(...)`                                   | Properties that are never shown.                                                                                                                    |
| `options(field, listOf(...))`                 | The choices of a text field or a list of texts.                                                                                                     |
| `derive(field) { value, size -> }`            | A value that follows from others, shown read-only and written on save. `size` is the size of the object's image. `hide = true` hides it.            |
| `check { value -> }`                          | A rule of your game; returns the problem or `null`.                                                                                                 |
| `isGrid = true`                               | Lists the objects as a grid of large images by default.                                                                                             |
| `badgeRole = shape`                           | Marks the objects in the list that have this shape, one of `shapes(...)`.                                                                           |

Fields that the description refers to, like `T::field`, must not have a `@SerialName`. Enum entries can have one.

The demos in [`demo/src`](https://github.com/Quillraven/kfg-editor/tree/main/demo/src/main/kotlin/io/github/quillraven/kfgeditor/demo) use most of these.
