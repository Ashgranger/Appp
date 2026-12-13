package com.fevro.browser.data

import android.content.Context
import android.telephony.TelephonyManager
import com.fevro.browser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Automatically detects whether the device is operating in Chinese Mainland so a single
 * global APK/AAB works seamlessly for both Chinese Mainland users (Baidu/Bing CN/Mainland sites,
 * no Google/Firebase calls) and non-China users (Google/global sites, Firebase Analytics).
 *
 * Detection layers:
 * 1. Offline instant signals (zero network traffic, safe before Privacy Policy consent):
 *    - Build-time override (-PchinaMainlandEdition=true)
 *    - Cached network probe result (within 24h)
 *    - SIM / mobile network ISO country == "CN"
 *    - Device IANA TimeZone in Mainland China (e.g. Asia/Shanghai, Asia/Urumqi)
 *    - Device Locale country == "CN" (excludes HK, MO, TW, SG)
 * 2. Post-consent network reachability fallback (handles Wi-Fi-only devices with non-CN locale/timezone):
 *    - Probes https://www.google.com/generate_204 vs https://cn.bing.com/ in parallel (2.5s timeout).
 *    - Only triggers Mainland mode when Google is unreachable AND Bing China is reachable.
 */
object RegionDetector {

    private const val PREFS_NAME = "fevro_region_prefs_v1"
    private const val KEY_PROBE_IS_CHINA = "probe_is_china"
    private const val KEY_PROBE_TIMESTAMP = "probe_timestamp"
    private const val PROBE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

    private val CHINA_MAINLAND_TIMEZONES = setOf(
        "Asia/Shanghai",
        "Asia/Chongqing",
        "Asia/Chungking",
        "Asia/Harbin",
        "Asia/Urumqi",
        "Asia/Kashgar",
        "PRC"
    )

    val isAutoDetectionEnabled: Boolean
        get() = BuildConfig.APPGALLERY_EDITION || BuildConfig.CHINA_MAINLAND_EDITION

    private val _isChinaMainlandFlow = MutableStateFlow(
        if (isAutoDetectionEnabled) {
            isOfflineChinaMainland(
                forceBuildFlag = BuildConfig.CHINA_MAINLAND_EDITION,
                simCountryIso = null,
                networkCountryIso = null,
                timeZoneId = TimeZone.getDefault().id,
                localeCountry = Locale.getDefault().country
            )
        } else {
            false
        }
    )
    val isChinaMainlandFlow: StateFlow<Boolean> = _isChinaMainlandFlow.asStateFlow()

    val isChinaMainland: Boolean
        get() = _isChinaMainlandFlow.value

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(3000, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    fun init(context: Context): Boolean {
        if (!isAutoDetectionEnabled) {
            _isChinaMainlandFlow.value = false
            return false
        }
        val appContext = context.applicationContext
        val telephony = runCatching {
            appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()
        val simIso = runCatching { telephony?.simCountryIso }.getOrNull()
        val netIso = runCatching { telephony?.networkCountryIso }.getOrNull()

        val offlineDetected = isOfflineChinaMainland(
            forceBuildFlag = BuildConfig.CHINA_MAINLAND_EDITION,
            simCountryIso = simIso,
            networkCountryIso = netIso,
            timeZoneId = TimeZone.getDefault().id,
            localeCountry = Locale.getDefault().country
        )
        val cachedProbe = readValidCachedProbe(appContext)
        val resolved = offlineDetected || (cachedProbe == true)
        _isChinaMainlandFlow.value = resolved
        return resolved
    }

    /**
     * Pure, unit-testable offline detection check.
     */
    fun isOfflineChinaMainland(
        forceBuildFlag: Boolean = BuildConfig.CHINA_MAINLAND_EDITION,
        simCountryIso: String?,
        networkCountryIso: String?,
        timeZoneId: String?,
        localeCountry: String?
    ): Boolean {
        if (forceBuildFlag) return true
        if (simCountryIso.equals("cn", ignoreCase = true)) return true
        if (networkCountryIso.equals("cn", ignoreCase = true)) return true
        if (timeZoneId != null && timeZoneId in CHINA_MAINLAND_TIMEZONES) return true
        if (localeCountry.equals("cn", ignoreCase = true)) return true
        return false
    }

    /**
     * Post-consent lightweight reachability probe for Wi-Fi-only Mainland China devices
     * that may have a non-CN locale and non-CN timezone configured.
     * Runs only on AppGallery / China editions; returns true if China Mainland network was newly confirmed.
     */
    suspend fun probeNetworkRegionIfNeeded(context: Context): Boolean {
        if (!isAutoDetectionEnabled || isChinaMainland) return false
        val appContext = context.applicationContext
        if (readValidCachedProbe(appContext) != null) return false

        return withContext(Dispatchers.IO) {
            val (googleReachable, chinaReachable) = coroutineScope {
                val googleJob = async { isUrlReachable("https://www.google.com/generate_204") }
                val chinaJob = async { isUrlReachable("https://cn.bing.com/") }
                googleJob.await() to chinaJob.await()
            }

            // If both failed, device is likely offline — do not cache a stale result.
            if (!googleReachable && !chinaReachable) {
                return@withContext false
            }

            val detectedChina = !googleReachable && chinaReachable
            saveCachedProbe(appContext, detectedChina)
            if (detectedChina) {
                _isChinaMainlandFlow.value = true
            }
            detectedChina
        }
    }

    private fun isUrlReachable(url: String): Boolean {
        val request = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .build()
        return runCatching {
            probeClient.newCall(request).execute().use { response ->
                response.code in 200..399
            }
        }.getOrDefault(false)
    }

    private fun readValidCachedProbe(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ts = prefs.getLong(KEY_PROBE_TIMESTAMP, 0L)
        if (ts <= 0L || (nowMillis - ts) > PROBE_CACHE_TTL_MS) return null
        return prefs.getBoolean(KEY_PROBE_IS_CHINA, false)
    }

    private fun saveCachedProbe(context: Context, isChina: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PROBE_IS_CHINA, isChina)
            .putLong(KEY_PROBE_TIMESTAMP, nowMillis)
            .apply()
    }

    internal fun setChinaMainlandForTesting(context: Context, isChina: Boolean) {
        saveCachedProbe(context.applicationContext, isChina)
        _isChinaMainlandFlow.value = isChina
    }

    internal fun resetForTesting(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        _isChinaMainlandFlow.value = isOfflineChinaMainland(
            forceBuildFlag = BuildConfig.CHINA_MAINLAND_EDITION,
            simCountryIso = null,
            networkCountryIso = null,
            timeZoneId = TimeZone.getDefault().id,
            localeCountry = Locale.getDefault().country
        )
    }
}
