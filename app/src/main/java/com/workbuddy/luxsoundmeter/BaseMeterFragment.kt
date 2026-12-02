package com.workbuddy.luxsoundmeter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

/**
 * 光照页与响度页的公共逻辑：渲染实时值、统计值、曲线，控制开始/停止与权限。
 */
abstract class BaseMeterFragment : Fragment() {

    protected abstract val meterType: MeterType
    protected abstract val layoutResId: Int
    protected abstract val accentColorRes: Int
    protected abstract val gaugeMax: Float
    protected abstract val iconRes: Int

    protected abstract fun formatValue(value: Float): String
    protected abstract fun describeLevel(value: Float): String

    private lateinit var gauge: GaugeView
    private lateinit var valueText: TextView
    private lateinit var levelText: TextView
    private lateinit var statusText: TextView
    private lateinit var minText: TextView
    private lateinit var maxText: TextView
    private lateinit var avgText: TextView
    private lateinit var durationText: TextView
    private lateinit var chart: TrendChartView
    private lateinit var btnToggle: MaterialButton
    private lateinit var hintText: TextView

    private var accentColor = 0

    private val durationHandler = Handler(Looper.getMainLooper())
    private val durationRunnable = object : Runnable {
        override fun run() {
            updateDuration()
            durationHandler.postDelayed(this, 1_000L)
        }
    }

    private val permissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) doStart() else Toast.makeText(
                requireContext(), R.string.sound_permission_denied, Toast.LENGTH_LONG
            ).show()
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(layoutResId, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        MeterEngine.init(requireContext())

        gauge = view.findViewById(R.id.gauge)
        valueText = view.findViewById(R.id.valueText)
        levelText = view.findViewById(R.id.levelText)
        statusText = view.findViewById(R.id.statusText)
        minText = view.findViewById(R.id.minText)
        maxText = view.findViewById(R.id.maxText)
        avgText = view.findViewById(R.id.avgText)
        durationText = view.findViewById(R.id.durationText)
        chart = view.findViewById(R.id.chart)
        btnToggle = view.findViewById(R.id.btnToggle)
        hintText = view.findViewById(R.id.hintText)

        accentColor = ContextCompat.getColor(requireContext(), accentColorRes)
        gauge.configure(
            gaugeMax,
            accentColor,
            ContextCompat.getColor(requireContext(), R.color.outline)
        )
        valueText.setTextColor(accentColor)
        levelText.setTextColor(accentColor)
        chart.setData(emptyList(), accentColor)
        btnToggle.setIconResource(iconRes)

        btnToggle.setOnClickListener {
            if (MeterEngine.isRecording(meterType)) doStop() else checkPermissionAndStart()
        }

        observeEngine()
        durationHandler.post(durationRunnable)
    }

    private fun observeEngine() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val flow = if (meterType == MeterType.LIGHT) MeterEngine.light else MeterEngine.sound
                flow.collect { render(it) }
            }
        }
    }

    private fun render(snapshot: MeterSnapshot) {
        if (!::valueText.isInitialized) return
        val hasData = snapshot.count > 0

        valueText.text = if (hasData) formatValue(snapshot.current) else "0"
        minText.text = if (hasData) formatValue(snapshot.min) else "—"
        maxText.text = if (hasData) formatValue(snapshot.max) else "—"
        avgText.text = if (hasData) formatValue(snapshot.avg) else "—"
        gauge.setValue(snapshot.current)
        chart.setData(snapshot.history, accentColor)

        val recording = snapshot.isRecording
        statusText.text = getString(if (recording) R.string.status_recording else R.string.status_idle)
        statusText.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (recording) R.color.danger else R.color.on_surface_variant
            )
        )
        btnToggle.text = getString(if (recording) R.string.stop_measure else R.string.start_measure)
        btnToggle.setIconResource(if (recording) R.drawable.ic_stop else iconRes)

        if (hasData) {
            levelText.text = describeLevel(snapshot.current)
            hintText.text = "${getString(R.string.samples)} ${snapshot.count}"
        } else {
            levelText.text = getString(R.string.idle_hint)
            hintText.text = if (meterType == MeterType.LIGHT && !MeterEngine.hasLightSensor())
                getString(R.string.light_no_sensor)
            else
                getString(R.string.idle_hint)
        }

        snapshot.error?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
        }
    }

    private fun checkPermissionAndStart() {
        if (meterType == MeterType.LIGHT && !MeterEngine.hasLightSensor()) {
            Toast.makeText(requireContext(), R.string.light_no_sensor, Toast.LENGTH_LONG).show()
            return
        }
        if (meterType == MeterType.SOUND &&
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        doStart()
    }

    protected fun doStart() {
        val action = if (meterType == MeterType.LIGHT)
            MeterService.ACTION_START_LIGHT
        else
            MeterService.ACTION_START_SOUND
        val intent = Intent(requireContext(), MeterService::class.java).apply { this.action = action }
        ContextCompat.startForegroundService(requireContext(), intent)
        setKeepScreenOn(true)
        Toast.makeText(requireContext(), R.string.sensor_started, Toast.LENGTH_SHORT).show()
    }

    private fun doStop() {
        val action = if (meterType == MeterType.LIGHT)
            MeterService.ACTION_STOP_LIGHT
        else
            MeterService.ACTION_STOP_SOUND
        val intent = Intent(requireContext(), MeterService::class.java).apply { this.action = action }
        requireContext().startService(intent)
        setKeepScreenOn(false)
        durationText.text = "00:00"
        Toast.makeText(requireContext(), R.string.sensor_stopped, Toast.LENGTH_SHORT).show()
    }

    private fun setKeepScreenOn(enabled: Boolean) {
        if (!SessionStore.loadSettings(requireContext()).keepScreenOn) return
        val window = requireActivity().window
        if (enabled) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun updateDuration() {
        if (!::durationText.isInitialized) return
        val snapshot = MeterEngine.current(meterType)
        if (snapshot.isRecording && snapshot.startTime > 0) {
            val seconds = (System.currentTimeMillis() - snapshot.startTime) / 1_000
            durationText.text = String.format("%02d:%02d", seconds / 60, seconds % 60)
        }
    }

    override fun onDestroyView() {
        durationHandler.removeCallbacks(durationRunnable)
        super.onDestroyView()
    }
}
