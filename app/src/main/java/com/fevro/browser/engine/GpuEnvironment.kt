package com.fevro.browser.engine

import android.annotation.SuppressLint
import android.os.Build

/**
 * Detects virtualized/emulated GPU environments (Android Emulator, Cuttlefish, SwiftShader)
 * that may lack a Linux DRM render node (`/dev/dri/renderD*`) so the browser can safely
 * disable hardware-only bitmap allocations and eager offscreen WebView GPU initialization
 * while preserving full hardware acceleration on physical Android devices.
 */
object GpuEnvironment {

    val isEmulatedGpu: Boolean by lazy {
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val device = Build.DEVICE.orEmpty().lowercase()
        val board = Build.BOARD.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val host = Build.HOST.orEmpty().lowercase()

        val qemuProp = readSystemProperty("ro.kernel.qemu")
        val bootQemuProp = readSystemProperty("ro.boot.qemu")
        val eglProp = readSystemProperty("ro.hardware.egl").lowercase()

        qemuProp == "1" ||
            bootQemuProp == "1" ||
            eglProp.contains("swiftshader") ||
            eglProp.contains("emulation") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf") ||
            hardware.contains("virtio") ||
            hardware.contains("qemu") ||
            hardware.contains("vbox") ||
            board.contains("cutf") ||
            board.contains("goldfish") ||
            board.contains("ranchu") ||
            device.startsWith("vsoc") ||
            device.startsWith("emu64") ||
            device.startsWith("generic") ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            product.contains("google_sdk") ||
            product.contains("vbox") ||
            product.startsWith("aosp_cf") ||
            product.startsWith("cf_") ||
            model.contains("emulator") ||
            model.contains("cuttlefish") ||
            model.contains("google_sdk") ||
            model.contains("android sdk") ||
            brand.startsWith("generic") ||
            manufacturer.contains("genymotion") ||
            fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("cuttlefish") ||
            fingerprint.contains("vbox") ||
            host.contains("qemu")
    }

    @SuppressLint("PrivateApi")
    private fun readSystemProperty(key: String): String {
        return runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val get = clazz.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, key, "") as? String).orEmpty().trim()
        }.getOrDefault("")
    }
}
