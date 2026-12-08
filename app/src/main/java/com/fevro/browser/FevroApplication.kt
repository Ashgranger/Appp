package com.fevro.browser

import android.app.Application
import com.fevro.browser.data.CrashReportManager

class FevroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReportManager.install(this)
    }
}
