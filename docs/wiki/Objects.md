## New objects

Existing objects can always be edited. `newFrom` also adds a button for new ones, and says which images they start from.

Give every animated object its own folder, and group the folders by category:

```text
sprite/
  characters/
    fox/        idle_0.png, idle_1.png, run_0.png, ...
    frog/       idle_0.png, ...
  props/        bush.png, sign.png
```

```kotlin
category<CharacterCfg>(name = "Characters", cfgFiles = "character/*.cfg", newFrom = "characters/*") {
    // ...
}
category<PropCfg>(name = "Props", cfgFiles = "props.cfg", newFrom = "props/*") {
    // ...
}
```

`newFrom` accepts single images and, in a category with animations, folders. Props can therefore be a mix of both.

The editor fills in the fields of `imagePath`, `size` and `objectName`. It also creates every animation whose images are
named `{type}_{frame}`: `run_0.png` and `run_1.png` become the animation `RUN`. The case does not matter.

A folder is offered if it directly holds an image of the first animation type, e.g. `idle_0.png`. In a pattern, `*` stands
for one level: `*` matches `fox` but not `characters/fox`, and `**` matches both. A single folder with the images of
several animated objects is not supported for creating objects.

The new object is saved where the category has its files: `character/*.cfg` gives each object its own file, and
`props.cfg` is a list that gets one more. Use a category per file, also if several of them share a config class.

## Required fields

A field of a config class without a default value is required and has a `*` in the property panel. While it is empty, it
is marked in red, listed as a problem, and nothing can be saved. This is how a new object starts, and also an object
whose file does not have the value, e.g. after you added a field to its class.

That works for texts, numbers, booleans and enums that are not hidden. Any other required field needs a default value if
the category can create objects. A file without it is not loaded and listed as a problem.

## Switching the image

The images for new objects can also be chosen for an existing object with **Switch image…**, which replaces the property of `imagePath`.
Animations are rebuilt from the new images, and each frame keeps the data of the one at its position. The editor lists
the animations whose number of frames changes before it does that.

## Deleting objects

The trash button of an object in the list or grid, or **Delete…** in its context menu, removes it after a confirmation. Saving
removes it from its file; a file that held only this object is deleted. Images are kept, and `Ctrl+Z` brings the object
back.
