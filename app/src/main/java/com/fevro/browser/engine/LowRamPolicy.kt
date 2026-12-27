package com.fevro.browser.engine

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context

/**
 * Adaptive memory policy so Fevro stays stable and responsive on budget / low-RAM
 * Android devices (Android Go, 2–3 GB RAM) without shrinking headroom on flagships.
 */
object LowRamPolicy {

    private const val LOW_RAM_BYTES_THRESHOLD = 3_758_096_384L // ~3.5 GB
    private const val MID_RAM_BYTES_THRESHOLD = 5_905_580_032L // ~5.5 GB

    @Volatile
    private var cachedSnapshot: MemoryProfile? = null

    data class MemoryProfile(
        val isLowRamDevice: Boolean,
        val totalMemBytes: Long
    )

    fun profile(context: Context): MemoryProfile {
        return cachedSnapshot ?: synchronized(this) {
            cachedSnapshot ?: readProfile(context.applicationContext).also { cachedSnapshot = it }
        }
    }

    private fun readProfile(context: Context): MemoryProfile {
        val am = runCatching {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull()
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val totalMem = runCatching {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)
        return MemoryProfile(isLowRamDevice = isLowRam, totalMemBytes = totalMem)
    }

    fun isLowRam(context: Context): Boolean {
        val p = profile(context)
        return isLowRamTier(p.isLowRamDevice, p.totalMemBytes)
    }

    fun isLowRamTier(isLowRamDevice: Boolean, totalMemBytes: Long): Boolean {
        return isLowRamDevice || (totalMemBytes in 1L..LOW_RAM_BYTES_THRESHOLD)
    }

    fun maxResidentWebViews(context: Context): Int {
        val p = profile(context)
        return maxResidentWebViews(p.isLowRamDevice, p.totalMemBytes)
    }

    fun maxResidentWebViews(isLowRamDevice: Boolean, totalMemBytes: Long): Int = when {
        isLowRamTier(isLowRamDevice, totalMemBytes) -> 2
        totalMemBytes in (LOW_RAM_BYTES_THRESHOLD + 1L)..MID_RAM_BYTES_THRESHOLD -> 4
        else -> 6
    }

    fun coilMemoryPercent(context: Context): Double {
        val p = profile(context)
        return coilMemoryPercent(p.isLowRamDevice, p.totalMemBytes)
    }

    fun coilMemoryPercent(isLowRamDevice: Boolean, totalMemBytes: Long): Double = when {
        isLowRamTier(isLowRamDevice, totalMemBytes) -> 0.12
        totalMemBytes in (LOW_RAM_BYTES_THRESHOLD + 1L)..MID_RAM_BYTES_THRESHOLD -> 0.20
        else -> 0.25
    }

    fun pdfCacheKb(context: Context): Int {
        val p = profile(context)
        return pdfCacheKb(p.isLowRamDevice, p.totalMemBytes)
    }

    fun pdfCacheKb(isLowRamDevice: Boolean, totalMemBytes: Long): Int {
        return if (isLowRamTier(isLowRamDevice, totalMemBytes)) 6 * 1024 else 16 * 1024
    }

    @Suppress("DEPRECATION")
    fun maxResidentOnTrim(level: Int, baseMax: Int): Int {
        val safeBase = baseMax.coerceAtLeast(1)
        val trimmed = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> 1
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> 1
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 2
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> 2
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> 1
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> 2
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> 3
            else -> safeBase
        }
        return trimmed.coerceAtMost(safeBase)
    }
}
