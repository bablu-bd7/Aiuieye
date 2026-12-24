package com.example.ui.animations

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Shared timing cues ported verbatim from assets/cues.json in the ITACHI repository.
 * Sound and picture share the same timestamps.
 */
object ItachiCue {
    val BootCage = floatArrayOf(0.46f, 0.64f, 0.80f)
    val BootGimbal = floatArrayOf(1.02f, 1.18f)
    const val BootLens = 1.40f
    const val BootIgnite = 1.72f
    const val BootTravel = 2.30f
    const val BootDock = 2.92f

    const val DeepUnlock = 0.16f
    val DeepCage = floatArrayOf(0.66f, 0.92f, 1.18f)
    const val DeepSpin = 1.95f
    const val DeepPeak = 3.05f
    const val DeepEnd = 3.90f

    const val RelaxLock = 0.62f
    const val RelaxEnd = 0.90f

    const val PanelLock = 0.28f
    const val PanelGlass = 0.56f
    const val PanelEnd = 1.30f
}

/**
 * Motion easing functions ported verbatim from src/Itachi.Spatial/Motion.cs (Mo).
 */
object Mo {
    fun sat(t: Float): Float = t.coerceIn(0f, 1f)

    fun ease(t: Float): Float {
        val x = sat(t)
        return x * x * x * (x * (6f * x - 15f) + 10f)
    }

    fun out(t: Float): Float {
        val x = sat(t)
        return 1f - (1f - x).pow(4f)
    }

    /** A heavy part on a rail: accelerates, arrives at speed and stops dead. */
    fun seat(t: Float, at: Float, travel: Float): Float {
        val u = sat((t - at + travel) / travel)
        return u * u * (2.2f - 1.2f * u)
    }

    /** Structure ringing after a part locks into place. */
    fun knock(t: Float, at: Float, f: Float = 26f, d: Float = 0.055f): Float {
        val u = t - at
        return if (u < 0f || u > 0.5f) 0f else exp(-u / d) * sin(u * f * (2f * PI.toFloat()))
    }

    fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
