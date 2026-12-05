package com.rosemary.enchantdsp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val svc = Intent(context, EnchantRealtimeDspService::class.java).apply {
                action = EnchantRealtimeDspService.ACTION_START
            }
            ContextCompat.startForegroundService(context, svc)
        }
    }
}
