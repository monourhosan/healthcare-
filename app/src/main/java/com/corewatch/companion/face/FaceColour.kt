package com.corewatch.companion.face

/**
 * The colours one can look for in the Face Gallery. They are read from a face's own picture, so imported faces have
 * them too. [dot]: how the colour is drawn in the app. No Android in here, so it is unit tested.
 */
enum class FaceColour(val label: String, val dot: Long) {
    RED("Red", 0xFFFF3B30),
    ORANGE("Orange", 0xFFFF9500),
    YELLOW("Yellow", 0xFFFFD60A),
    GREEN("Green", 0xFF34C759),
    CYAN("Cyan", 0xFF32D3E6),
    BLUE("Blue", 0xFF2F7BFF),
    PURPLE("Purple", 0xFF9B51E0),
    PINK("Pink", 0xFFFF6FB5),
    MONO("Black and white", 0xFFFFFFFF);

    companion object {
        /** Below this share of coloured pixels among the lit ones, a face counts as black and white. */
        private const val COLOURED = 0.10f

        /** A second colour counts when it is at least this strong compared with the first. */
        private const val SECOND = 0.6f

        /** The one or two main colours of a picture ([pixels] as ARGB). Black counts for nothing: most faces are on black. */
        fun of(pixels: IntArray): Set<FaceColour> {
            val weight = FloatArray(entries.size)
            var lit = 0
            var coloured = 0
            for (p in pixels) {
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val max = maxOf(r, g, b)
                if (max < 70) continue
                lit++
                val spread = max - minOf(r, g, b)
                val saturation = spread / max.toFloat()
                if (saturation < 0.3f) continue
                coloured++
                val hue = when (max) {
                    r -> 60f * (g - b) / spread
                    g -> 120f + 60f * (b - r) / spread
                    else -> 240f + 60f * (r - g) / spread
                }.let { if (it < 0) it + 360 else it }
                weight[ofHue(hue, saturation, max).ordinal] += saturation * max
            }
            if (lit == 0 || coloured < lit * COLOURED) return setOf(MONO)
            val ranked = entries.sortedByDescending { weight[it.ordinal] }
            return ranked.take(2).filter { weight[it.ordinal] >= weight[ranked[0].ordinal] * SECOND }.toSet()
        }

        private fun ofHue(hue: Float, saturation: Float, max: Int) = when {
            hue < 14 || hue >= 346 -> if (saturation < 0.55f && max > 180) PINK else RED
            hue < 43 -> ORANGE
            hue < 68 -> YELLOW
            hue < 162 -> GREEN
            hue < 196 -> CYAN
            hue < 248 -> BLUE
            hue < 290 -> PURPLE
            else -> PINK
        }
    }
}