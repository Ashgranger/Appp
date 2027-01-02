package com.fevro.browser.util

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi

/**
 * Checks whether Fevro Browser currently holds Android's default browser role and builds
 * the native system prompt Intent (RoleManager on Android 10+, Default Apps settings fallback).
 */
object DefaultBrowserHelper {

    fun isDefaultBrowser(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleResult = Api29RoleHelper.isBrowserRoleHeld(context)
                if (roleResult != null) return roleResult
            }
            val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Api33ResolveHelper.resolveDefaultActivity(context, probeIntent)
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolveInfo?.activityInfo?.packageName == context.packageName
        }.getOrDefault(false)
    }

    fun createRequestDefaultBrowserIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Api29RoleHelper.createRequestIntentOrNull(context)?.let { return it }
        }
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private object Api29RoleHelper {
        fun isBrowserRoleHeld(context: Context): Boolean? {
            val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
            if (!roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) return null
            return roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
        }

        fun createRequestIntentOrNull(context: Context): Intent? {
            val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
            return if (roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
            ) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
            } else {
                null
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33ResolveHelper {
        fun resolveDefaultActivity(context: Context, intent: Intent) =
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
    }
}
