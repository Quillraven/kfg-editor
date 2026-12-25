package io.github.quillraven.kfgeditor.ui

/** A side that an object can face, as a step on the grid of a direction picker: [column] and [row] from 0 to 2. */
enum class Side(internal val column: Int, internal val row: Int, private vararg val names: String) {
    NORTH(1, 0, "N", "UP"),
    NORTH_EAST(2, 0, "NE", "UP_RIGHT", "RIGHT_UP"),
    EAST(2, 1, "E", "RIGHT"),
    SOUTH_EAST(2, 2, "SE", "DOWN_RIGHT", "RIGHT_DOWN"),
    SOUTH(1, 2, "S", "DOWN"),
    SOUTH_WEST(0, 2, "SW", "DOWN_LEFT", "LEFT_DOWN"),
    WEST(0, 1, "W", "LEFT"),
    NORTH_WEST(0, 0, "NW", "UP_LEFT", "LEFT_UP");

    companion object {
        /** Returns the side for the direction [name] in any case, e.g. `LEFT` or `north_east`, or `null` if unknown. */
        fun of(name: String): Side? = entries.firstOrNull { side ->
            side.name.equals(name, ignoreCase = true) || side.names.any { it.equals(name, ignoreCase = true) }
        }
    }
}
