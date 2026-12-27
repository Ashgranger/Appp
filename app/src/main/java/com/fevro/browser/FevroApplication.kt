package com.fevro.browser

import android.app.Application
import android.content.ComponentCallbacks2
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.fevro.browser.data.CrashReportManager
import com.fevro.browser.data.RegionDetector
import com.fevro.browser.engine.GpuEnvironment
import com.fevro.browser.engine.LowRamPolicy
import com.fevro.browser.engine.SecureDnsResolver
import com.fevro.browser.ui.components.PrivacyConsentStore
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FevroApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        val isChinaMainland = RegionDetector.init(this)
        val requiresConsentGate = BuildConfig.APPGALLERY_EDITION || BuildConfig.CHINA_MAINLAND_EDITION
        val canCollectAnalyticsNow = BuildConfig.FIREBASE_ANALYTICS_ENABLED &&
            !isChinaMainland &&
            (!requiresConsentGate || PrivacyConsentStore.isAccepted(this))
        if (canCollectAnalyticsNow) {
            runCatching {
                if (FirebaseApp.getApps(this).isEmpty()) {
                    FirebaseApp.initializeApp(this)
                }
                FirebaseAnalytics.getInstance(this).setAnalyticsCollectionEnabled(true)
            }.onFailure { Log.w("FevroApplication", "Firebase init skipped", it) }
        }
        CrashReportManager.install(this)
    }

    override fun newImageLoader(): ImageLoader {
        val isLowRam = LowRamPolicy.isLowRam(this)
        val hardenedClient = OkHttpClient.Builder()
            .dns(SecureDnsResolver.PublicOnlyDns)
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(hardenedClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(LowRamPolicy.coilMemoryPercent(this))
                    .build()
            }
            .allowRgb565(isLowRam)
            .allowHardware(!GpuEnvironment.isEmulatedGpu && !isLowRam)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
