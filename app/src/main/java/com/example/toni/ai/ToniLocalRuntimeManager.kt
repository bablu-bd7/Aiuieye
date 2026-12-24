package com.example.toni.ai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.toni.voice.RECOMMENDED_INFERENCE_THREADS
import java.io.File

data class DeviceCapabilities(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val primaryAbi: String,
    val cpuCores: Int,
    val recommendedThreads: Int,
    val batteryPercent: Int?,
    val charging: Boolean,
    val lowRamDevice: Boolean
) {
    val tierLabel: String
        get() = when {
            totalRamMb <= 1536L -> "Ultra-light (<=1.5 GB RAM): cloud or tiny wake-word only"
            totalRamMb <= 3072L -> "Light (2–3 GB RAM): cloud recommended; tiny quantized models only"
            totalRamMb <= 5120L -> "Mid (4–5 GB RAM): up to ~1B–2B Q4 local models"
            else -> "Capable (6+ GB RAM): up to ~3B–4B Q4 local models"
        }

    fun canSafelyRun(requiredRamMb: Long, requiredStorageMb: Long): Boolean =
        availableRamMb >= requiredRamMb && freeStorageMb >= requiredStorageMb
}

data class LocalModelEntry(
    val name: String,
    val sizeBytes: Long,
    val file: File
)

/**
 * Inspects real Android RAM, storage, ABI, CPU, and battery metrics to gate local model
 * installation and execution safely across devices (including 1 GB RAM phones).
 */
class ToniLocalRuntimeManager(private val context: Context) {

    val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    fun inspectDevice(): DeviceCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageMb = (stat.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        return DeviceCapabilities(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            freeStorageMb = freeStorageMb,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            recommendedThreads = RECOMMENDED_INFERENCE_THREADS,
            batteryPercent = batteryPct,
            charging = charging,
            lowRamDevice = am.isLowRamDevice || totalRamMb <= 1536L
        )
    }

    fun installedModels(): List<LocalModelEntry> =
        modelsDir.listFiles().orEmpty()
            .filter { it.isFile && (it.name.endsWith(".gguf", true) || it.name.endsWith(".onnx", true)) }
            .map { LocalModelEntry(it.name, it.length(), it) }
            .sortedBy { it.name }

    fun customWakeWordModel(): File? =
        modelsDir.listFiles().orEmpty().firstOrNull {
            it.isFile && it.name.endsWith(".onnx", true) && it.name.contains("toni", true)
        }
}
