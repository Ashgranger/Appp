package com.fevro.browser

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.fevro.browser.data.CrashReportManager
import com.fevro.browser.engine.GpuEnvironment
import com.fevro.browser.engine.SecureDnsResolver
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FevroApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
            if (BuildConfig.FIREBASE_ANALYTICS_ENABLED) {
                FirebaseAnalytics.getInstance(this).setAnalyticsCollectionEnabled(true)
            }
        }.onFailure { Log.w("FevroApplication", "Firebase init skipped", it) }
        CrashReportManager.install(this)
    }

    override fun newImageLoader(): ImageLoader {
        val hardenedClient = OkHttpClient.Builder()
            .dns(SecureDnsResolver.PublicOnlyDns)
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(hardenedClient)
            .allowHardware(!GpuEnvironment.isEmulatedGpu)
            .build()
    }
}
