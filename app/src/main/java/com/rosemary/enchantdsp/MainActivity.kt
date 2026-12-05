package com.rosemary.enchantdsp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Native Dark-Amber Studio UI for Rosemary Enchant Real-Time DSP + Auto-EQ APK.
 * Built programmatically in Kotlin for zero XML layout bloat and instant reactivity.
 */
class MainActivity : AppCompatActivity() {

    private val uiHandler = Handler(Looper.getMainLooper())
    private lateinit var tvLiveMode: TextView
    private lateinit var tvLiveSession: TextView
    private lateinit var pbBass: ProgressBar
    private lateinit var pbMid: ProgressBar
    private lateinit var pbTreble: ProgressBar
    private val bandOffsetViews = ArrayList<TextView>(10)

    private val telemetryTick = object : Runnable {
        override fun run() {
            tvLiveMode.text = DspState.liveModeLabel
            tvLiveSession.text = if (DspState.serviceRunning) {
                "● Đang xử lý Real-Time (Session 0 · ${DspState.activeSessionCount} luồng)"
            } else {
                "○ Dịch vụ đang dừng"
            }
            pbBass.progress = (DspState.liveBassEnergy * 100).toInt().coerceIn(0, 100)
            pbMid.progress = (DspState.liveMidEnergy * 100).toInt().coerceIn(0, 100)
            pbTreble.progress = (DspState.liveTrebleEnergy * 100).toInt().coerceIn(0, 100)
            for (i in 0 until minOf(10, bandOffsetViews.size)) {
                val off = DspState.liveOffsetsDb[i]
                bandOffsetViews[i].text = if (off >= 0.05f) "+%.1f".format(off) else "0.0"
            }
            uiHandler.postDelayed(this, 100L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestAudioPermissions()
        setContentView(buildStudioUi())
        startDspService()
    }

    override fun onResume() {
        super.onResume()
        uiHandler.post(telemetryTick)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(telemetryTick)
        super.onPause()
    }

    private fun requestAudioPermissions() {
        val perms = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 202)
        }
    }

    private fun startDspService() {
        val i = Intent(this, EnchantRealtimeDspService::class.java).apply {
            action = EnchantRealtimeDspService.ACTION_START
        }
        ContextCompat.startForegroundService(this, i)
    }

    private fun refreshDspService() {
        val i = Intent(this, EnchantRealtimeDspService::class.java).apply {
            action = EnchantRealtimeDspService.ACTION_REFRESH
        }
        startService(i)
    }

    private fun buildStudioUi(): ScrollView {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D11"))
            setPadding(px(16), px(20), px(16), px(32))
        }

        // Header
        root.addView(TextView(this).apply {
            text = "Rosemary Enchant Real-Time DSP"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F59E0B"))
        })
        tvLiveSession = TextView(this).apply {
            text = "Đang khởi động dịch vụ Real-Time..."
            textSize = 12f
            setTextColor(Color.parseColor("#10B981"))
            setPadding(0, px(4), 0, px(12))
        }
        root.addView(tvLiveSession)

        // Card 1: Master + Auto-EQ Real-Time Live Telemetry
        val autoCard = makeCard(px(14))
        autoCard.addView(makeSwitchRow("Bật xử lý DSP Real-Time (Global Mix)", DspState.masterEnabled) { on ->
            DspState.masterEnabled = on
            refreshDspService()
        })
        autoCard.addView(makeSwitchRow("Auto-EQ Thông Minh (Tự nâng Bass / Treble)", DspState.autoEqEnabled) { on ->
            DspState.autoEqEnabled = on
            refreshDspService()
        })

        tvLiveMode = TextView(this).apply {
            text = DspState.liveModeLabel
            textSize = 13f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, px(8), 0, px(8))
        }
        autoCard.addView(tvLiveMode)

        pbBass = makeEnergyMeter(autoCard, "Năng lượng Bass (25–220 Hz)")
        pbMid = makeEnergyMeter(autoCard, "Năng lượng Vocal/Mid (250–3.2k Hz)")
        pbTreble = makeEnergyMeter(autoCard, "Năng lượng Treble/Air (3.6k–18k Hz)")

        autoCard.addView(makeSliderRow("Tự nâng Bass khi đoạn nhiều trầm", 0, 60, (DspState.bassAutoBoostDb * 10).toInt(), { "+%.1f dB".format(it / 10f) }) { v ->
            DspState.bassAutoBoostDb = v / 10f
        })
        autoCard.addView(makeSliderRow("Tự nâng Treble khi đoạn chỉ có treble", 0, 60, (DspState.trebleAutoBoostDb * 10).toInt(), { "+%.1f dB".format(it / 10f) }) { v ->
            DspState.trebleAutoBoostDb = v / 10f
        })
        autoCard.addView(makeSliderRow("Tự nổi giọng khi đoạn Vocal", 0, 40, (DspState.vocalAutoBoostDb * 10).toInt(), { "+%.1f dB".format(it / 10f) }) { v ->
            DspState.vocalAutoBoostDb = v / 10f
        })
        autoCard.addView(makeSliderRow("Độ nhạy nhận diện đoạn nhạc", 0, 100, DspState.autoSensitivity, { "$it%" }) { v ->
            DspState.autoSensitivity = v
        })
        root.addView(autoCard)

        // Card 2: Bass Slam + Surround + Limiter
        val toneCard = makeCard(px(14))
        toneCard.addView(makeSectionTitle("Dolby Vòm 3D & Bass Đập Chống Bể"))
        toneCard.addView(makeSwitchRow("Bật Vòm 3D Spatializer", DspState.dolbySpatialEnabled) { on ->
            DspState.dolbySpatialEnabled = on
            refreshDspService()
        })
        toneCard.addView(makeSliderRow("Lực Bass đập & rung (MBC)", 0, 100, DspState.bassSlamDrive, { "$it%" }) { v ->
            DspState.bassSlamDrive = v
            refreshDspService()
        })
        toneCard.addView(makeSliderRow("Độ rộng vòm 3D", 0, 100, DspState.surroundWidth, { "$it%" }) { v ->
            DspState.surroundWidth = v
            refreshDspService()
        })
        toneCard.addView(makeSliderRow("Khuếch đại âm lượng (Loudness)", 0, 60, (DspState.loudnessBoostDb * 10).toInt(), { "+%.1f dB".format(it / 10f) }) { v ->
            DspState.loudnessBoostDb = v / 10f
            refreshDspService()
        })
        root.addView(toneCard)

        // Card 3: 10-Band EQ + Live Auto-EQ Offsets
        val eqCard = makeCard(px(14))
        eqCard.addView(makeSectionTitle("Equalizer 10 dải nền + Bù Auto-EQ Live"))
        val labels = arrayOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz")
        for (i in 0 until 10) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, px(4), 0, px(4))
            }
            val tvFreq = TextView(this).apply {
                text = labels[i]
                textSize = 11f
                setTypeface(Typeface.MONOSPACE, Typeface.NORMAL)
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(px(54), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val tvBase = TextView(this).apply {
                text = "%+.1f".format(DspState.baseBandsDb[i])
                textSize = 11f
                setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(Color.parseColor("#F59E0B"))
                layoutParams = LinearLayout.LayoutParams(px(44), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val sb = SeekBar(this).apply {
                max = 48 // -12.0 to +12.0 step 0.5
                progress = ((DspState.baseBandsDb[i] + 12f) * 2f).toInt().coerceIn(0, 48)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val db = (p / 2f) - 12f
                        DspState.baseBandsDb[i] = db
                        tvBase.text = "%+.1f".format(db)
                        if (fromUser) refreshDspService()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            val tvAuto = TextView(this).apply {
                text = "0.0"
                textSize = 10.5f
                setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(px(42), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            bandOffsetViews.add(tvAuto)
            row.addView(tvFreq)
            row.addView(tvBase)
            row.addView(sb)
            row.addView(tvAuto)
            eqCard.addView(row)
        }
        root.addView(eqCard)

        // Card 4: SKSU Root Keep-Alive & Anti-Dropout
        val rootCard = makeCard(px(14))
        rootCard.addView(makeSectionTitle("Chống HyperOS tắt ngầm (1-Chạm SKSU Root)"))
        val btnRoot = Button(this).apply {
            text = "Cấp quyền Root & Khóa chạy nền vĩnh viễn"
            setBackgroundColor(Color.parseColor("#F59E0B"))
            setTextColor(Color.parseColor("#0B0D11"))
            setOnClickListener {
                Thread {
                    val msg = RootHelper.applyHyperOsKeepAliveAndPermissions(packageName)
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        startDspService()
                    }
                }.start()
            }
        }
        rootCard.addView(btnRoot)
        root.addView(rootCard)

        return ScrollView(this).apply { addView(root) }
    }

    private fun makeCard(pad: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.parseColor("#13161D"))
        setPadding(pad, pad, pad, pad)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = pad }
    }

    private fun makeSectionTitle(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#F8FAFC"))
        setPadding(0, 0, 0, (8 * resources.displayMetrics.density).toInt())
    }

    private fun makeSwitchRow(label: String, initial: Boolean, onToggle: (Boolean) -> Unit): Switch =
        Switch(this).apply {
            text = label
            isChecked = initial
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13f
            setPadding(0, (6 * resources.displayMetrics.density).toInt(), 0, (6 * resources.displayMetrics.density).toInt())
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }

    private fun makeEnergyMeter(parent: LinearLayout, label: String): ProgressBar {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            setPadding(0, 0, 0, (6 * resources.displayMetrics.density).toInt())
        }
        parent.addView(pb)
        return pb
    }

    private fun makeSliderRow(
        label: String,
        minVal: Int,
        maxVal: Int,
        initial: Int,
        fmt: (Int) -> String,
        onChange: (Int) -> Unit
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6 * resources.displayMetrics.density).toInt(), 0, (4 * resources.displayMetrics.density).toInt())
        }
        val tv = TextView(this).apply {
            text = "$label: ${fmt(initial)}"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        val sb = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (initial - minVal).coerceIn(0, maxVal - minVal)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val actual = p + minVal
                    tv.text = "$label: ${fmt(actual)}"
                    if (fromUser) onChange(actual)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(tv)
        box.addView(sb)
        return box
    }
}
