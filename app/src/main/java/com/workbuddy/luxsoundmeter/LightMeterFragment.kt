package com.workbuddy.luxsoundmeter

import java.util.Locale

/** 光照检测页 */
class LightMeterFragment : BaseMeterFragment() {

    override val meterType: MeterType = MeterType.LIGHT
    override val layoutResId: Int = R.layout.fragment_light
    override val accentColorRes: Int = R.color.light_accent
    override val gaugeMax: Float = 2_000f
    override val iconRes: Int = R.drawable.ic_light

    override fun formatValue(value: Float): String =
        String.format(Locale.getDefault(), "%.0f", value)

    override fun describeLevel(value: Float): String = getString(
        when {
            value < 10f -> R.string.light_dark
            value < 100f -> R.string.light_dim
            value < 500f -> R.string.light_normal
            value < 2_000f -> R.string.light_bright
            else -> R.string.light_strong
        }
    )
}
