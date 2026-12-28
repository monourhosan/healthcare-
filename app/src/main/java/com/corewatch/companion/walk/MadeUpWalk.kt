package com.corewatch.companion.walk

import com.corewatch.companion.WatchHub
import com.corewatch.companion.insights.Fix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Random
import kotlin.math.cos
import kotlin.math.hypot

/** Debug builds only: a walk around some blocks in the middle of an ocean, to look at the pages without going out. */
internal object MadeUpWalk {
    /** Metres east and north, and the speed on the way there. */
    private val WAY = listOf(
        Triple(0.0, 0.0, 0.0), Triple(420.0, 60.0, 1.25), Triple(640.0, 520.0, 1.45), Triple(1180.0, 600.0, 1.5), Triple(1420.0, 1130.0, 1.2), Triple(980.0, 1500.0, 1.35), Triple(330.0, 1330.0, 1.55),
        Triple(120.0, 900.0, 1.4), Triple(-260.0, 640.0, 1.1), Triple(-180.0, 210.0, 1.3), Triple(0.0, 0.0, 1.35),
    )
    private const val LAT = -20.0
    private const val LON = -150.0
    private const val EVERY = 2_000L

    fun start(hub: WatchHub, minutes: Int) {
        val began = System.currentTimeMillis() - minutes * 60_000L
        hub.routes.pretend(began)
        hub.scope.launch {
            val r = Random(7)
            var leg = 1; var x = 0.0; var y = 0.0; var dx = 0.0; var dy = 0.0; var n = 0
            while (hub.routes.live.value?.start == began) {
                val t = began + n++ * EVERY
                (t - System.currentTimeMillis()).let { if (it > 0) delay(it) else if (n % 50 == 0) delay(1) }
                val to = WAY[leg]
                val left = hypot(to.first - x, to.second - y)
                val step = to.third * EVERY / 1000
                if (left <= step) { x = to.first; y = to.second; leg = if (leg == WAY.lastIndex) 1 else leg + 1 } else { x += (to.first - x) / left * step; y += (to.second - y) / left * step }
                dx = dx * 0.95 + r.nextGaussian() * 0.8; dy = dy * 0.95 + r.nextGaussian() * 0.8
                hub.routes.onFix(Fix(t, LAT + (y + dy) / 111_195, LON + (x + dx) / (111_195 * cos(Math.toRadians(LAT))), 5f, 20 + 40 * (y / 1500)))
            }
        }
    }
}
