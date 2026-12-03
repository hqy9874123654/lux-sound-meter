package com.workbuddy.luxsoundmeter

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale

/** 设置页：阈值提醒与显示偏好，独立成底部导航的一个页面 */
class SettingsFragment : Fragment() {

    private lateinit var switchAlert: MaterialSwitch
    private lateinit var editLight: EditText
    private lateinit var editSound: EditText
    private lateinit var switchKeepOn: MaterialSwitch

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        switchAlert = view.findViewById(R.id.switchAlert)
        editLight = view.findViewById(R.id.editLightThreshold)
        editSound = view.findViewById(R.id.editSoundThreshold)
        switchKeepOn = view.findViewById(R.id.switchKeepOn)
        val btnSave = view.findViewById<MaterialButton>(R.id.btnSaveSettings)

        val current = SessionStore.loadSettings(requireContext())
        switchAlert.isChecked = current.alertEnabled
        editLight.setText(plain(current.lightThreshold))
        editSound.setText(plain(current.soundThreshold))
        switchKeepOn.isChecked = current.keepScreenOn

        btnSave.setOnClickListener { saveAndApply() }
    }

    override fun onPause() {
        super.onPause()
        // 离开页面时自动保存，避免用户忘记点保存按钮
        if (::switchAlert.isInitialized) saveAndApply(silent = true)
    }

    private fun saveAndApply(silent: Boolean = false) {
        val updated = AppSettings(
            alertEnabled = switchAlert.isChecked,
            lightThreshold = editLight.text.toString().toFloatOrNull() ?: 1_000f,
            soundThreshold = editSound.text.toString().toFloatOrNull() ?: 85f,
            keepScreenOn = switchKeepOn.isChecked
        )
        SessionStore.saveSettings(requireContext(), updated)
        MeterEngine.alertEnabled = updated.alertEnabled
        MeterEngine.lightAlertThreshold = updated.lightThreshold
        MeterEngine.soundAlertThreshold = updated.soundThreshold
        if (!silent) Toast.makeText(requireContext(), R.string.settings_saved, Toast.LENGTH_SHORT).show()
    }

    private fun plain(value: Float): String =
        if (value >= 100f) String.format(Locale.getDefault(), "%.0f", value)
        else String.format(Locale.getDefault(), "%.1f", value)
}
