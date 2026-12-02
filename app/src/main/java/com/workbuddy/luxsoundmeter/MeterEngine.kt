package com.workbuddy.luxsoundmeter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 测量引擎：管理光线传感器与麦克风采集，持续统计最低/最高/平均值，
 * 通过 StateFlow 向界面推送实时快照。使用单例 + 应用上下文，切换页面不会中断记录。
 */
object MeterEngine : SensorEventListener {

    private const val MAX_HISTORY = 120
    private const val VIBRATION_COOLDOWN_MS = 2_500L

    private var appContext: Context? = null
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null
    private var handlerThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var soundMeter: SoundMeter? = null

    private val _light = MutableStateFlow(MeterSnapshot(type = MeterType.LIGHT))
    val light: StateFlow<MeterSnapshot> = _light.asStateFlow()

    private val _sound = MutableStateFlow(MeterSnapshot(type = MeterType.SOUND))
    val sound: StateFlow<MeterSnapshot> = _sound.asStateFlow()

    // ---- 光照累计量 ----
    private var lightMin = Float.MAX_VALUE
    private var lightMax = -Float.MAX_VALUE
    private var lightSum = 0.0
    private var lightCount = 0
    private var lightStartTime = 0L
    private var lightRecording = false
    private val lightHistory = mutableListOf<Float>()

    // ---- 声音累计量 ----
    private var soundMin = Float.MAX_VALUE
    private var soundMax = -Float.MAX_VALUE
    private var soundSum = 0.0
    private var soundCount = 0
    private var soundStartTime = 0L
    private var soundRecording = false
    private val soundHistory = mutableListOf<Float>()

    // ---- 用户设置（由前台服务/界面写入） ----
    @Volatile var alertEnabled: Boolean = false
    @Volatile var lightAlertThreshold: Float = 1_000f
    @Volatile var soundAlertThreshold: Float = 85f

    private var lastVibrationAt = 0L

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        sensorManager = appContext!!.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        handlerThread = HandlerThread("LightSensorWorker").apply { start() }
        sensorHandler = Handler(handlerThread!!.looper)
    }

    fun hasLightSensor(): Boolean = lightSensor != null

    fun isRecording(type: MeterType): Boolean = when (type) {
        MeterType.LIGHT -> lightRecording
        MeterType.SOUND -> soundRecording
    }

    fun current(type: MeterType): MeterSnapshot = when (type) {
        MeterType.LIGHT -> _light.value
        MeterType.SOUND -> _sound.value
    }

    /** 开始测量，返回是否成功启动 */
    fun start(type: MeterType): Boolean = when (type) {
        MeterType.LIGHT -> startLight()
        MeterType.SOUND -> startSound()
    }

    private fun startLight(): Boolean {
        val sensor = lightSensor
        if (sensor == null) {
            _light.value = _light.value.copy(error = "此设备没有光线传感器")
            return false
        }
        if (lightRecording) return true

        lightMin = Float.MAX_VALUE
        lightMax = -Float.MAX_VALUE
        lightSum = 0.0
        lightCount = 0
        lightHistory.clear()
        lightStartTime = System.currentTimeMillis()
        lightRecording = true

        sensorManager?.registerListener(
            this, sensor, SensorManager.SENSOR_DELAY_UI, sensorHandler
        )
        _light.value = MeterSnapshot(type = MeterType.LIGHT, isRecording = true,
            startTime = lightStartTime)
        return true
    }

    private fun startSound(): Boolean {
        if (soundRecording) return true

        val meter = SoundMeter { db -> recordSoundValue(db) }
        if (!meter.start()) {
            _sound.value = _sound.value.copy(error = "无法启动麦克风，请检查权限")
            return false
        }

        soundMeter = meter
        soundMin = Float.MAX_VALUE
        soundMax = -Float.MAX_VALUE
        soundSum = 0.0
        soundCount = 0
        soundHistory.clear()
        soundStartTime = System.currentTimeMillis()
        soundRecording = true
        _sound.value = MeterSnapshot(type = MeterType.SOUND, isRecording = true,
            startTime = soundStartTime)
        return true
    }

    /** 停止测量并返回最终快照（用于保存历史） */
    fun stop(type: MeterType): MeterSnapshot = when (type) {
        MeterType.LIGHT -> stopLight()
        MeterType.SOUND -> stopSound()
    }

    private fun stopLight(): MeterSnapshot {
        if (lightRecording) {
            sensorManager?.unregisterListener(this, lightSensor)
            lightRecording = false
        }
        val snapshot = lightSnapshot().copy(isRecording = false)
        _light.value = snapshot
        return snapshot
    }

    private fun stopSound(): MeterSnapshot {
        if (soundRecording) {
            soundMeter?.stop()
            soundMeter = null
            soundRecording = false
        }
        val snapshot = soundSnapshot().copy(isRecording = false)
        _sound.value = snapshot
        return snapshot
    }

    fun stopAll() {
        if (lightRecording) stopLight()
        if (soundRecording) stopSound()
    }

    fun buildSession(snapshot: MeterSnapshot): MeterSession? {
        if (snapshot.count == 0) return null
        return MeterSession(
            type = snapshot.type,
            startTime = if (snapshot.startTime > 0) snapshot.startTime else System.currentTimeMillis(),
            endTime = System.currentTimeMillis(),
            min = snapshot.min,
            max = snapshot.max,
            avg = snapshot.avg,
            count = snapshot.count
        )
    }

    // ---- SensorEventListener ----
    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_LIGHT && lightRecording && event.values.isNotEmpty()) {
            recordLightValue(event.values[0].coerceAtLeast(0f))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun recordLightValue(value: Float) {
        lightMin = minOf(lightMin, value)
        lightMax = maxOf(lightMax, value)
        lightSum += value.toDouble()
        lightCount++
        appendHistory(lightHistory, value)
        _light.value = lightSnapshot()
        if (alertEnabled && value >= lightAlertThreshold) maybeVibrate()
    }

    private fun recordSoundValue(value: Float) {
        soundMin = minOf(soundMin, value)
        soundMax = maxOf(soundMax, value)
        soundSum += value.toDouble()
        soundCount++
        appendHistory(soundHistory, value)
        _sound.value = soundSnapshot()
        if (alertEnabled && value >= soundAlertThreshold) maybeVibrate()
    }

    private fun appendHistory(list: MutableList<Float>, value: Float) {
        list.add(value)
        if (list.size > MAX_HISTORY) list.removeAt(0)
    }

    private fun lightSnapshot() = MeterSnapshot(
        type = MeterType.LIGHT,
        isRecording = lightRecording,
        current = if (lightCount > 0) lightHistory.last() else 0f,
        min = if (lightCount > 0) lightMin else 0f,
        max = if (lightCount > 0) lightMax else 0f,
        avg = if (lightCount > 0) (lightSum / lightCount).toFloat() else 0f,
        count = lightCount,
        history = lightHistory.toList(),
        startTime = lightStartTime
    )

    private fun soundSnapshot() = MeterSnapshot(
        type = MeterType.SOUND,
        isRecording = soundRecording,
        current = if (soundCount > 0) soundHistory.last() else 0f,
        min = if (soundCount > 0) soundMin else 0f,
        max = if (soundCount > 0) soundMax else 0f,
        avg = if (soundCount > 0) (soundSum / soundCount).toFloat() else 0f,
        count = soundCount,
        history = soundHistory.toList(),
        startTime = soundStartTime
    )

    private fun maybeVibrate() {
        val now = System.currentTimeMillis()
        if (now - lastVibrationAt < VIBRATION_COOLDOWN_MS) return
        lastVibrationAt = now
        val ctx = appContext ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(180)
                }
            }
        } catch (_: Exception) {
            // 无震动硬件时忽略
        }
    }
}
