package com.workbuddy.luxsoundmeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.workbuddy.luxsoundmeter.databinding.ActivityMainBinding
import java.util.Locale

/** 主页面：底部导航 + 左右滑动切换三个功能页 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val pages = listOf(LightMeterFragment(), SoundMeterFragment(), HistoryFragment())

    private val notificationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        MeterEngine.init(this)
        applySettings()

        binding.viewPager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = pages.size
            override fun createFragment(position: Int) = pages[position]
        }
        binding.viewPager.orientation = ViewPager2.ORIENTATION_HORIZONTAL

        binding.bottomNav.setOnItemSelectedListener { item ->
            binding.viewPager.currentItem = when (item.itemId) {
                R.id.nav_light -> 0
                R.id.nav_sound -> 1
                R.id.nav_history -> 2
                else -> 0
            }
            true
        }

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val target = when (position) {
                    0 -> R.id.nav_light
                    1 -> R.id.nav_sound
                    else -> R.id.nav_history
                }
                if (binding.bottomNav.selectedItemId != target) {
                    binding.bottomNav.selectedItemId = target
                }
            }
        })

        requestNotificationPermission()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.top_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            showSettingsDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showSettingsDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_settings, null)
        val current = SessionStore.loadSettings(this)

        val switchAlert = view.findViewById<MaterialSwitch>(R.id.switchAlert)
        val editLight = view.findViewById<EditText>(R.id.editLightThreshold)
        val editSound = view.findViewById<EditText>(R.id.editSoundThreshold)
        val switchKeepOn = view.findViewById<MaterialSwitch>(R.id.switchKeepOn)

        switchAlert.isChecked = current.alertEnabled
        editLight.setText(plain(current.lightThreshold))
        editSound.setText(plain(current.soundThreshold))
        switchKeepOn.isChecked = current.keepScreenOn

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings)
            .setView(view)
            .setPositiveButton(R.string.ok) { _, _ ->
                val updated = AppSettings(
                    alertEnabled = switchAlert.isChecked,
                    lightThreshold = editLight.text.toString().toFloatOrNull() ?: 1_000f,
                    soundThreshold = editSound.text.toString().toFloatOrNull() ?: 85f,
                    keepScreenOn = switchKeepOn.isChecked
                )
                SessionStore.saveSettings(this, updated)
                applySettings()
                Toast.makeText(this, R.string.ok, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applySettings() {
        val settings = SessionStore.loadSettings(this)
        MeterEngine.alertEnabled = settings.alertEnabled
        MeterEngine.lightAlertThreshold = settings.lightThreshold
        MeterEngine.soundAlertThreshold = settings.soundThreshold
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun plain(value: Float): String =
        if (value >= 100f) String.format(Locale.getDefault(), "%.0f", value)
        else String.format(Locale.getDefault(), "%.1f", value)
}
