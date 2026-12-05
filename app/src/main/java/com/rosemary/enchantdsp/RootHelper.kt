package com.rosemary.enchantdsp

import java.io.DataOutputStream

/**
 * Optional SKSU / KernelSU Root helper for Redmi Note 10S (HyperOS 3.3):
 * Grants RECORD_AUDIO (for Global Mix Visualizer FFT), whitelists app from HyperOS
 * background killer, and boosts Dolby/Audio priority in one tap.
 */
object RootHelper {
    fun applyHyperOsKeepAliveAndPermissions(packageName: String): String {
        val cmds = listOf(
            "pm grant $packageName android.permission.RECORD_AUDIO",
            "pm grant $packageName android.permission.POST_NOTIFICATIONS",
            "dumpsys deviceidle whitelist +$packageName",
            "cmd appops set $packageName RUN_IN_BACKGROUND allow",
            "cmd appops set $packageName RUN_ANY_IN_BACKGROUND allow",
            "settings put system dolby_enable 1",
            "settings put secure spatial_audio_enabled 1",
            "echo ROOT_OPTIMIZE_OK"
        )
        return try {
            val proc = Runtime.getRuntime().exec("su")
            val out = DataOutputStream(proc.outputStream)
            for (c in cmds) {
                out.writeBytes("$c\n")
            }
            out.writeBytes("exit\n")
            out.flush()
            val text = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            if (text.contains("ROOT_OPTIMIZE_OK")) {
                "Đã cấp quyền Root + Chống HyperOS tắt ngầm thành công!"
            } else {
                "Đã thực thi su (kiểm tra quyền trong SKSU Manager)."
            }
        } catch (e: Exception) {
            "Chưa cấp quyền Root SKSU cho app: ${e.message}"
        }
    }
}
