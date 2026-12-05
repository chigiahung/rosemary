package com.rosemary.enchantdsp

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.util.Log
import kotlin.math.max
import kotlin.math.min

/**
 * Always-On Real-Time Audio DSP Engine using Android API 28+ DynamicsProcessing
 * bound to Global Output Mix (audioSessionId = 0) + Live Visualizer FFT Auto-EQ.
 *
 * Unlike static XML overlays that randomly detach when switching apps on HyperOS 3.3,
 * this engine keeps DynamicsProcessing + Virtualizer alive across Spotify, YouTube,
 * TikTok, Zing MP3, Bluetooth LDAC, 3.5mm Hi-Res, and Dual Speakers.
 */
class DspAudioEngine(
    private val onAutoEqFrame: (AutoEqAnalyzer.FrameResult) -> Unit
) {
    private var dynamics: DynamicsProcessing? = null
    private var virtualizer: Virtualizer? = null
    private var visualizer: Visualizer? = null
    private val analyzer = AutoEqAnalyzer()

    private val postEq = DynamicsProcessing.Eq(true, true, 10)
    private val mbc = DynamicsProcessing.Mbc(true, true, 3)
    private val limiter = DynamicsProcessing.Limiter(true, true, 0, 1.2f, 65f, 14f, -0.9f, 0f)

    fun start(sessionId: Int = 0) {
        stop()
        try {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false, 0,   // PreEQ off (we do 10-band PostEQ + MBC + Limiter)
                true, 3,    // 3-Band Multi-Band Compressor (Bass Slam / Warm Mid / Air)
                true, 10,   // 10-Band Parametric/Graphic PostEQ + Real-Time Auto-EQ
                true        // Soft-Knee Anti-Clip Limiter
            ).build()

            val dp = DynamicsProcessing(0, sessionId, cfg)
            dp.enabled = DspState.masterEnabled
            dynamics = dp

            initMbcAndBands()
            applyStaticAndDynamicGains(FloatArray(10))

            // Attach 3D Spatial Virtualizer alongside system Dolby Atmos
            runCatching {
                val virt = Virtualizer(0, sessionId)
                virt.enabled = DspState.masterEnabled && DspState.dolbySpatialEnabled
                if (virt.strengthSupported) {
                    virt.setStrength((DspState.surroundWidth * 10).coerceIn(0, 1000).toShort())
                }
                virtualizer = virt
            }

            // Attach 1024-pt FFT Visualizer at 20 Hz for Real-Time Adaptive Auto-EQ
            startVisualizer(sessionId)
            Log.i("RosemaryDSP", "Real-Time DynamicsProcessing attached on session $sessionId")
        } catch (e: Exception) {
            Log.e("RosemaryDSP", "Failed to attach DynamicsProcessing: ${e.message}")
        }
    }

    private fun startVisualizer(sessionId: Int) {
        runCatching {
            val viz = Visualizer(sessionId)
            val range = Visualizer.getCaptureSizeRange()
            viz.captureSize = min(1024, range[1]).coerceAtLeast(range[0])
            val rate = min(20000, Visualizer.getMaxCaptureRate()) // 20 Hz update
            viz.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft == null || !DspState.masterEnabled) return
                    val result = analyzer.analyzeFft(fft, samplingRate)
                    applyStaticAndDynamicGains(result.bandOffsetsDb)
                    onAutoEqFrame(result)
                }
            }, rate, false, true)
            viz.enabled = true
            visualizer = viz
        }.onFailure {
            Log.w("RosemaryDSP", "Visualizer unavailable (grant RECORD_AUDIO): ${it.message}")
        }
    }

    private fun initMbcAndBands() {
        val cutoffs = floatArrayOf(45f, 90f, 180f, 360f, 720f, 1450f, 2900f, 5800f, 11500f, 20000f)
        for (i in 0 until 10) {
            postEq.getBand(i).apply {
                isEnabled = true
                cutoffFrequency = cutoffs[i]
                gain = DspState.baseBandsDb[i]
            }
        }

        // Band 0: Sub-Bass & Kick Slam (20-180 Hz)
        mbc.getBand(0).apply {
            isEnabled = true
            cutoffFrequency = 180f
            attackTime = 10f
            releaseTime = 120f
            ratio = 2.4f
            threshold = -10f
            kneeWidth = 4f
            noiseGateThreshold = -80f
            expanderRatio = 1f
            preGain = 0f
            postGain = ((DspState.bassSlamDrive - 40) * 0.06f).coerceIn(0f, 4.0f)
        }
        // Band 1: Warm Mid / Vocal (180-2800 Hz)
        mbc.getBand(1).apply {
            isEnabled = true
            cutoffFrequency = 2800f
            attackTime = 16f
            releaseTime = 150f
            ratio = 1.6f
            threshold = -11f
            kneeWidth = 4f
            noiseGateThreshold = -80f
            expanderRatio = 1f
            preGain = 0f
            postGain = 0.5f
        }
        // Band 2: Treble Sparkle & Air (2800-20000 Hz)
        mbc.getBand(2).apply {
            isEnabled = true
            cutoffFrequency = 20000f
            attackTime = 6f
            releaseTime = 90f
            ratio = 1.9f
            threshold = -8.5f
            kneeWidth = 3f
            noiseGateThreshold = -80f
            expanderRatio = 1f
            preGain = 0f
            postGain = 1.0f
        }
    }

    fun refreshStaticSettings() {
        val dp = dynamics ?: return
        runCatching {
            dp.enabled = DspState.masterEnabled
            mbc.getBand(0).postGain = ((DspState.bassSlamDrive - 40) * 0.06f).coerceIn(0f, 4.0f)
            dp.setMbcAllChannelsTo(mbc)

            limiter.threshold = DspState.limiterCeilingDb
            limiter.postGain = (DspState.loudnessBoostDb * 0.6f).coerceIn(0f, 3.6f)
            dp.setLimiterAllChannelsTo(limiter)

            virtualizer?.let { v ->
                v.enabled = DspState.masterEnabled && DspState.dolbySpatialEnabled
                if (v.strengthSupported) {
                    v.setStrength((DspState.surroundWidth * 10).coerceIn(0, 1000).toShort())
                }
            }
            applyStaticAndDynamicGains(DspState.liveOffsetsDb)
        }
    }

    private fun applyStaticAndDynamicGains(autoOffsets: FloatArray) {
        val dp = dynamics ?: return
        if (!DspState.masterEnabled) return
        runCatching {
            var peakBand = 0f
            for (i in 0 until 10) {
                val off = if (DspState.autoEqEnabled && i < autoOffsets.size) autoOffsets[i] else 0f
                val totalDb = (DspState.baseBandsDb[i] + off).coerceIn(-12f, 14f)
                postEq.getBand(i).gain = totalDb
                peakBand = max(peakBand, totalDb)
            }
            // Auto anti-clip input gain headroom compensation (works seamlessly with 200% MiSound)
            val autoPreAmp = -min(10.5f, max(0f, peakBand * 0.55f))
            dp.setInputGainAllChannelsTo(autoPreAmp + DspState.loudnessBoostDb * 0.45f)
            dp.setPostEqAllChannelsTo(postEq)
            dp.setLimiterAllChannelsTo(limiter)
        }
    }

    fun isHealthy(): Boolean = dynamics != null && runCatching { dynamics?.enabled == DspState.masterEnabled }.getOrDefault(false)

    fun stop() {
        runCatching { visualizer?.enabled = false; visualizer?.release() }
        runCatching { virtualizer?.enabled = false; virtualizer?.release() }
        runCatching { dynamics?.enabled = false; dynamics?.release() }
        visualizer = null
        virtualizer = null
        dynamics = null
        analyzer.reset()
    }
}
