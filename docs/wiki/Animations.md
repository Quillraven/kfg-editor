An animated object has a folder of images, and a frame is one of them with a duration. Name the fields that hold them,
and the editor reads and writes them:

```kotlin
imagePath(CharacterCfg::imagePath)  // the images of a character, e.g. sprite/characters/fox/
animations(CharacterCfg::animations) {
    image(FrameCfg::image)          // the image of a frame, e.g. sprite/characters/fox/run_0.png
    duration(FrameCfg::duration)    // in seconds
}
size(CharacterCfg::size)            // filled in from the image and pixelsPerUnit
```

Adding frames this way needs default values for all other fields of the frame class.

If a frame does not simply store the file name, say how to get it and how to create a frame from it:

```kotlin
image { it.file.removeSuffix(".png") }  // frame to file name
newFrame { fileName -> ... }            // file name to frame, or null
```

`imagePath { }` works the same way for special cases.

There are three optional settings for `animations`: `types(...)` and `directions(...)` limit what the editor offers, and
`parseImage { }` is for files that are not named `{type}_{frame}` or `{type}_{direction}_{frame}`.
