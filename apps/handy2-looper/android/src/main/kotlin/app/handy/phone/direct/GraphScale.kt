package app.handy.phone.direct

/** Samples already use full-travel coordinates. Reserve space for the handle at both ends. */
internal class GraphScale(height: Int, density: Float, percent: Int, top: Boolean) {
    val padding = minOf(21 * density, height / 3f)
    private val travel = height - 2 * padding
    fun y(position: Double) = padding + (1 - position).toFloat() * travel

    val start = y(if (top) 1.0 else percent / 100.0)
    val end = y(if (top) 1 - percent / 100.0 else 0.0)
    val center = (start + end) / 2
    val margin = padding * (17f / 21)
}
