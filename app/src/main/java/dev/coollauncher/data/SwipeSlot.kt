package dev.coollauncher.data

/**
 * The six sideways swipes on the home screen: right and left, each split into three equal bands
 * of the screen by where the finger lands. [name] is what gets saved, so don't rename these.
 */
enum class SwipeSlot(val right: Boolean, val band: Int) {
    RightTop(true, 0), RightMiddle(true, 1), RightBottom(true, 2),
    LeftTop(false, 0), LeftMiddle(false, 1), LeftBottom(false, 2);

    /** An empty middle or bottom slot does what the top one on its side does. */
    val top: SwipeSlot get() = if (right) RightTop else LeftTop
    val bandName: String get() = BANDS[band]

    companion object {
        private val BANDS = listOf("Top", "Middle", "Bottom")

        fun at(right: Boolean, y: Float, height: Float): SwipeSlot {
            val band = if (height <= 0f) 0 else (y / height * 3).toInt().coerceIn(0, 2)
            return entries.first { it.right == right && it.band == band }
        }
    }
}
