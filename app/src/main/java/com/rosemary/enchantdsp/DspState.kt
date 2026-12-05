package com.rosemary.enchantdsp

/**
 * Shared real-time DSP & Auto-EQ state synchronized between MainActivity UI
 * and the persistent EnchantRealtimeDspService.
 */
object DspState {
    val EQ_FREQS_HZ = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    @Volatile var masterEnabled: Boolean = true
    @Volatile var autoEqEnabled: Boolean = true
    @Volatile var dolbySpatialEnabled: Boolean = true
    @Volatile var bassSlamDrive: Int = 90          // 0..100
    @Volatile var surroundWidth: Int = 88            // 0..100
    @Volatile var loudnessBoostDb: Float = 3.8f
    @Volatile var limiterCeilingDb: Float = -0.9f

    // Adaptive Auto-EQ parameters
    @Volatile var bassAutoBoostDb: Float = 4.2f
    @Volatile var trebleAutoBoostDb: Float = 4.0f
    @Volatile var vocalAutoBoostDb: Float = 2.0f
    @Volatile var autoSensitivity: Int = 74              // 0..100
    @Volatile var autoSmoothness: Int = 65                // 0..100

    // Base 10-band EQ gains (dB) pre-calibrated from your Rosemary Enchant DSP Workbench
    val baseBandsDb = floatArrayOf(7.5f, 8.5f, 6.5f, 2.5f, -0.5f, 0.5f, 2.0f, 3.5f, 4.0f, 3.0f)

    // Live telemetry updated at 20 Hz by AutoEqAnalyzer
    @Volatile var liveModeLabel: String = "Đang chờ nhạc..."
    @Volatile var liveBassEnergy: Float = 0f
    @Volatile var liveMidEnergy: Float = 0f
    @Volatile var liveTrebleEnergy: Float = 0f
    @Volatile var liveOffsetsDb = FloatArray(10)
    @Volatile var activeSessionCount: Int = 0
    @Volatile var serviceRunning: Boolean = false
}
