package com.workbuddy.luxsoundmeter

/** 测量类型 */
enum class MeterType {
    LIGHT, SOUND
}

/**
 * 一次完整测量的统计结果（保存到历史）
 */
data class MeterSession(
    val id: Long = System.currentTimeMillis(),
    val type: MeterType,
    val startTime: Long,
    val endTime: Long,
    val min: Float,
    val max: Float,
    val avg: Float,
    val count: Int
) {
    val durationMillis: Long get() = (endTime - startTime).coerceAtLeast(0L)
}

/**
 * 传感器实时状态快照（驱动 UI）
 */
data class MeterSnapshot(
    val type: MeterType = MeterType.LIGHT,
    val isRecording: Boolean = false,
    val current: Float = 0f,
    val min: Float = 0f,
    val max: Float = 0f,
    val avg: Float = 0f,
    val count: Int = 0,
    val history: List<Float> = emptyList(),
    val startTime: Long = 0L,
    val error: String? = null
)
