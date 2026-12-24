// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.voice

import java.io.File

/**
 * Recommends inference thread count based on fast vs. slow CPU cores.
 */
fun voiceThreads(maxFreqs: List<Long>, cores: Int): Int {
    val slowest = maxFreqs.minOrNull()
    val fast = maxFreqs.count { it > (slowest ?: 0) }
    return (if (fast > 0) fast else cores / 2).coerceIn(2, 4)
}

val RECOMMENDED_INFERENCE_THREADS: Int by lazy {
    val cores = Runtime.getRuntime().availableProcessors()
    val freqs = (0 until cores).mapNotNull { cpu ->
        runCatching { File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
    }
    voiceThreads(freqs, cores)
}
