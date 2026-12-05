package com.rosemary.enchantdsp

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Real-Time 20 Hz Spectral Auto-EQ Analyzer for Android Visualizer FFT data:
 * - Treble-only / sparkle passage -> smoothly lifts 4kHz, 8kHz, 16kHz higher
 * - Bass-only / heavy 808 drop   -> smoothly lifts 31Hz, 62Hz, 125Hz higher
 * - Vocal-focused bridge         -> smoothly clarifies 1kHz, 2kHz, 4kHz
 * - Full-mix chorus              -> balances dynamic gain safely under Limiter ceiling
 */
class AutoEqAnalyzer {

    data class FrameResult(
        val modeLabel: String,
        val bassEnergy: Float,
        val midEnergy: Float,
        val trebleEnergy: Float,
        val bandOffsetsDb: FloatArray
    )

    private val prevOffsets = FloatArray(10)

    fun reset() {
        prevOffsets.fill(0f)
    }

    /**
     * Parses Android Visualizer.getFft(byteArray) format:
     * fft[0] = DC, fft[1] = Nyquist, fft[2*k] = Re(k), fft[2*k+1] = Im(k)
     */
    fun analyzeFft(fft: ByteArray, samplingRateMilliHz: Int): FrameResult {
        if (!DspState.autoEqEnabled || fft.size < 32) {
            decayOffsets(0.72f)
            return FrameResult(
                modeLabel = if (DspState.autoEqEnabled) "Đang chờ nhạc..." else "Auto-EQ đang tắt",
                bassEnergy = 0f,
                midEnergy = 0f,
                trebleEnergy = 0f,
                bandOffsetsDb = prevOffsets.copyOf()
            )
        }

        val sampleRateHz = max(8000f, samplingRateMilliHz / 1000f)
        val nBins = fft.size / 2
        val mags = FloatArray(nBins)
        mags[0] = abs(fft[0].toInt()) / 128f
        for (k in 1 until nBins) {
            val re = fft[2 * k].toFloat()
            val im = fft[2 * k + 1].toFloat()
            mags[k] = min(1f, hypot(re, im) / 96f)
        }

        val binHz = sampleRateHz / fft.size.toFloat()
        val bassRaw = bandRms(mags, binHz, 25f, 220f)
        val midRaw = bandRms(mags, binHz, 250f, 3200f)
        val trebleRaw = bandRms(mags, binHz, 3600f, 18000f)

        val bassEnergy = bassRaw.coerceIn(0f, 1f)
        val midEnergy = (midRaw * 1.15f).coerceIn(0f, 1f)
        val trebleEnergy = (trebleRaw * 1.65f).coerceIn(0f, 1f)
        val total = bassEnergy + midEnergy + trebleEnergy

        if (total < 0.055f) {
            decayOffsets(0.80f)
            return FrameResult("Đang chờ nhạc...", bassEnergy, midEnergy, trebleEnergy, prevOffsets.copyOf())
        }

        val bassRatio = bassEnergy / total
        val midRatio = midEnergy / total
        val trebleRatio = trebleEnergy / total

        val sensNorm = DspState.autoSensitivity / 100f
        val sensFactor = 0.65f + sensNorm * 0.70f
        val threshold = 0.49f - sensNorm * 0.13f

        val targets = FloatArray(10)
        val label: String

        if (trebleRatio >= threshold && trebleRatio > bassRatio * 1.28f && trebleEnergy > 0.08f) {
            val strength = (((trebleRatio - threshold + 0.14f) / 0.42f) * sensFactor).coerceIn(0.25f, 1f)
            val lift = DspState.trebleAutoBoostDb * strength
            targets[6] = lift * 0.32f // 2kHz
            targets[7] = lift * 0.78f // 4kHz
            targets[8] = lift * 1.00f // 8kHz
            targets[9] = lift * 0.92f // 16kHz
            label = "Đoạn Treble → Nâng Treble +%.1f dB".format(lift)
        } else if (bassRatio >= threshold && bassRatio > trebleRatio * 1.28f && bassEnergy > 0.09f) {
            val strength = (((bassRatio - threshold + 0.14f) / 0.42f) * sensFactor).coerceIn(0.25f, 1f)
            val lift = DspState.bassAutoBoostDb * strength
            targets[0] = lift * 0.92f // 31Hz
            targets[1] = lift * 1.00f // 62Hz
            targets[2] = lift * 0.82f // 125Hz
            targets[3] = lift * 0.28f // 250Hz
            label = "Đoạn Bass → Đẩy Bass +%.1f dB".format(lift)
        } else if (midRatio >= threshold + 0.04f && midEnergy > 0.09f) {
            val strength = (((midRatio - threshold + 0.12f) / 0.42f) * sensFactor).coerceIn(0.25f, 1f)
            val lift = DspState.vocalAutoBoostDb * strength
            targets[4] = lift * 0.35f // 500Hz
            targets[5] = lift * 0.85f // 1kHz
            targets[6] = lift * 1.00f // 2kHz
            targets[7] = lift * 0.55f // 4kHz
            label = "Đoạn Vocal → Nổi lời +%.1f dB".format(lift)
        } else {
            val bLift = DspState.bassAutoBoostDb * 0.28f
            val tLift = DspState.trebleAutoBoostDb * 0.26f
            targets[0] = bLift * 0.70f
            targets[1] = bLift
            targets[2] = bLift * 0.70f
            targets[7] = tLift * 0.70f
            targets[8] = tLift
            targets[9] = tLift * 0.80f
            label = "Full Mix → Cân bằng chống bể"
        }

        val smoothNorm = (DspState.autoSmoothness / 100f).coerceIn(0f, 1f)
        val attackAlpha = 0.44f - smoothNorm * 0.28f
        val releaseAlpha = 0.24f - smoothNorm * 0.16f

        for (i in 0 until 10) {
            val alpha = if (targets[i] > prevOffsets[i]) attackAlpha else releaseAlpha
            val next = prevOffsets[i] + (targets[i] - prevOffsets[i]) * alpha
            prevOffsets[i] = if (abs(next) < 0.04f) 0f else next.coerceIn(-4f, 6.5f)
        }

        return FrameResult(label, bassEnergy, midEnergy, trebleEnergy, prevOffsets.copyOf())
    }

    private fun bandRms(mags: FloatArray, binHz: Float, minHz: Float, maxHz: Float): Float {
        val start = max(1, floor(minHz / binHz).toInt())
        val end = min(mags.size - 1, ceil(maxHz / binHz).toInt())
        if (end < start) return 0f
        var sumSq = 0f
        var count = 0
        for (i in start..end) {
            sumSq += mags[i] * mags[i]
            count++
        }
        return if (count > 0) sqrt(sumSq / count) else 0f
    }

    private fun decayOffsets(factor: Float) {
        for (i in 0 until 10) {
            prevOffsets[i] *= factor
            if (abs(prevOffsets[i]) < 0.05f) prevOffsets[i] = 0f
        }
    }
}
