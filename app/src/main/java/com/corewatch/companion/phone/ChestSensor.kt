package com.corewatch.companion.phone

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import com.corewatch.companion.insights.Biquad
import com.corewatch.companion.insights.ChestPulse
import com.corewatch.companion.insights.ChestResult

/**
 * Records the phone's acceleration while it lies on the chest. Needs no permission, and nothing of the recording is stored:
 * only the results are.
 */
class ChestSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var thread: HandlerThread? = null

    /** Slow sensors can't time a heartbeat well enough. */
    val usable: Boolean get() = sensor != null && sensor.minDelay in 1..10_500

    // Guarded by this.
    private var n = 0
    private val t = LongArray(MOST)
    private val x = FloatArray(MOST)
    private val y = FloatArray(MOST)
    private val z = FloatArray(MOST)
    private val wave = FloatArray(MOST)
    private var filters = emptyList<Biquad>()
    private var first = 0f

    @Synchronized
    fun start(): Boolean {
        stop()
        n = 0
        filters = listOf(Biquad.high(6.0, ChestPulse.RATE.toDouble()), Biquad.low(40.0, ChestPulse.RATE.toDouble()))
        val th = HandlerThread("chest").also { it.start(); thread = it }
        return sensor != null && manager.registerListener(this, sensor, 1_000_000 / ChestPulse.RATE, Handler(th.looper))
    }

    @Synchronized
    fun stop() {
        manager?.unregisterListener(this)
        thread?.quitSafely()
        thread = null
    }

    /** Starts over, for the moment the user has settled down. */
    @Synchronized
    fun clear() { n = 0 }

    @Synchronized
    override fun onSensorChanged(e: SensorEvent) {
        if (n >= MOST) return
        if (filters.isNotEmpty() && n == 0) first = e.values[2]
        t[n] = e.timestamp; x[n] = e.values[0]; y[n] = e.values[1]; z[n] = e.values[2]
        wave[n] = filters.fold((e.values[2] - first).toDouble()) { v, f -> f.next(v) }.toFloat()
        n++
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

    /** Seconds recorded since [start] or [clear]. */
    @Synchronized
    fun seconds(): Double = if (n < 2) 0.0 else (t[n - 1] - t[0]) / 1e9

    /** The last [count] samples of the heartbeat, for the moving line on the screen. */
    @Synchronized
    fun tail(count: Int): FloatArray = wave.copyOfRange(maxOf(0, n - count), n)

    /** Works out the result. Takes a moment, so not for the main thread. */
    fun result(): ChestResult {
        val (a, b, c, d) = synchronized(this) { Copy(t.copyOf(n), x.copyOf(n), y.copyOf(n), z.copyOf(n)) }
        return ChestPulse.analyse(a, b, c, d)
    }

    /** For developers: samples a second, and how much each axis trembles in the range of a heartbeat, in thousandths of g. */
    fun noise(): String {
        val (a, b, c, d) = synchronized(this) { Copy(t.copyOf(n), x.copyOf(n), y.copyOf(n), z.copyOf(n)) }
        if (a.size < 400) return "only ${a.size} samples"
        fun f(v: FloatArray) = ChestPulse.band(ChestPulse.even(a, v), 6.0, 40.0).drop(200).let { y -> kotlin.math.sqrt(y.sumOf { it * it } / y.size) / 9.81 * 1000 }
        return "%d samples, %.1f a second, noise x %.2f y %.2f z %.2f mg, %d different z values".format(a.size, (a.size - 1) / ((a.last() - a.first()) / 1e9), f(b), f(c), f(d), d.toSet().size)
    }

    private data class Copy(val t: LongArray, val x: FloatArray, val y: FloatArray, val z: FloatArray)

    private companion object { /** Two minutes, also when a phone sends more often than asked. */ const val MOST = 60_000 }
}