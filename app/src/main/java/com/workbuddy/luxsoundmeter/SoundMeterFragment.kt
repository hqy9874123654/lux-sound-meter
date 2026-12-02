package com.workbuddy.luxsoundmeter

import java.util.Locale

/** 响度检测页 */
class SoundMeterFragment : BaseMeterFragment() {

    override val meterType: MeterType = MeterType.SOUND
    override val layoutResId: Int = R.layout.fragment_sound
    override val accentColorRes: Int = R.color.sound_accent
    override val gaugeMax: Float = 120f
    override val iconRes: Int = R.drawable.ic_sound

    override fun formatValue(value: Float): String =
        String.format(Locale.getDefault(), "%.1f", value)

    override fun describeLevel(value: Float): String = getString(
        when {
            value < 40f -> R.string.sound_quiet
            value < 60f -> R.string.sound_normal
            value < 75f -> R.string.sound_noisy
            value < 90f -> R.string.sound_very_noisy
            else -> R.string.sound_danger
        }
    )
}
