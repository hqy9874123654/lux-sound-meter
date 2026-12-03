package com.workbuddy.luxsoundmeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.workbuddy.luxsoundmeter.databinding.ActivityMainBinding

/** 主页面：底部导航切换四个独立页面（光照 / 响度 / 历史 / 设置），无左右滑动 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notificationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        MeterEngine.init(this)
        applySettings()

        // 首次进入只添加首页；其余页面按需懒加载，重建时由系统自动恢复
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .add(R.id.fragmentContainer, LightMeterFragment(), TAG_LIGHT)
                .commit()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            showPage(
                when (item.itemId) {
                    R.id.nav_sound -> TAG_SOUND
                    R.id.nav_history -> TAG_HISTORY
                    R.id.nav_settings -> TAG_SETTINGS
                    else -> TAG_LIGHT
                }
            )
            true
        }

        requestNotificationPermission()
    }

    /** 按需懒加载页面：第一次切换到某个 tab 时才创建对应 Fragment */
    private fun showPage(tag: String) {
        val transaction = supportFragmentManager.beginTransaction()
        TAGS.forEach { t ->
            val fragment = supportFragmentManager.findFragmentByTag(t)
            if (fragment != null) {
                if (t == tag) transaction.show(fragment) else transaction.hide(fragment)
            }
        }
        if (supportFragmentManager.findFragmentByTag(tag) == null) {
            val fragment = when (tag) {
                TAG_SOUND -> SoundMeterFragment()
                TAG_HISTORY -> HistoryFragment()
                TAG_SETTINGS -> SettingsFragment()
                else -> LightMeterFragment()
            }
            transaction.add(R.id.fragmentContainer, fragment, tag)
            TAGS.forEach { t ->
                if (t != tag) supportFragmentManager.findFragmentByTag(t)?.let { transaction.hide(it) }
            }
        }
        transaction.commit()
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

    companion object {
        private const val TAG_LIGHT = "light"
        private const val TAG_SOUND = "sound"
        private const val TAG_HISTORY = "history"
        private const val TAG_SETTINGS = "settings"
        private val TAGS = listOf(TAG_LIGHT, TAG_SOUND, TAG_HISTORY, TAG_SETTINGS)
    }
}
