package com.workbuddy.luxsoundmeter

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 用户设置 */
data class AppSettings(
    val alertEnabled: Boolean = false,
    val lightThreshold: Float = 1_000f,
    val soundThreshold: Float = 85f,
    val keepScreenOn: Boolean = true
)

/** 历史记录与设置的本地持久化（SharedPreferences + JSON） */
object SessionStore {

    private const val PREF_NAME = "meter_prefs"
    private const val KEY_SESSIONS = "sessions"
    private const val KEY_ALERT = "alert_enabled"
    private const val KEY_LIGHT_TH = "light_threshold"
    private const val KEY_SOUND_TH = "sound_threshold"
    private const val KEY_KEEP_ON = "keep_screen_on"
    private const val MAX_SESSIONS = 200

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun loadSessions(context: Context): List<MeterSession> {
        val raw = prefs(context).getString(KEY_SESSIONS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> jsonToSession(array.getJSONObject(i)) }
                .sortedByDescending { it.startTime }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addSession(context: Context, session: MeterSession) {
        val list = loadSessions(context).toMutableList()
        list.add(0, session)
        saveSessions(context, list.take(MAX_SESSIONS))
    }

    fun clearSessions(context: Context) {
        prefs(context).edit().putString(KEY_SESSIONS, JSONArray().toString()).apply()
    }

    private fun saveSessions(context: Context, sessions: List<MeterSession>) {
        val array = JSONArray()
        sessions.forEach { array.put(sessionToJson(it)) }
        prefs(context).edit().putString(KEY_SESSIONS, array.toString()).apply()
    }

    fun loadSettings(context: Context): AppSettings {
        val p = prefs(context)
        return AppSettings(
            alertEnabled = p.getBoolean(KEY_ALERT, false),
            lightThreshold = p.getFloat(KEY_LIGHT_TH, 1_000f),
            soundThreshold = p.getFloat(KEY_SOUND_TH, 85f),
            keepScreenOn = p.getBoolean(KEY_KEEP_ON, true)
        )
    }

    fun saveSettings(context: Context, settings: AppSettings) {
        prefs(context).edit().apply {
            putBoolean(KEY_ALERT, settings.alertEnabled)
            putFloat(KEY_LIGHT_TH, settings.lightThreshold)
            putFloat(KEY_SOUND_TH, settings.soundThreshold)
            putBoolean(KEY_KEEP_ON, settings.keepScreenOn)
            apply()
        }
    }

    /** 导出历史到「下载」目录，返回是否成功 */
    fun exportCsv(context: Context, sessions: List<MeterSession>): Boolean {
        if (sessions.isEmpty()) return false
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "感知仪表_$stamp.csv"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                ) ?: return false
                context.contentResolver.openOutputStream(uri)?.use { writeCsv(it, sessions) }
                    ?: return false
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, fileName)).use { writeCsv(it, sessions) }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun writeCsv(out: OutputStream, sessions: List<MeterSession>) {
        val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        writer.write("\uFEFF") // Excel 识别 UTF-8 中文的 BOM
        writer.write("类型,开始时间,结束时间,时长(秒),最低,最高,平均,采样点")
        writer.newLine()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sessions.forEach { s ->
            val row = listOf(
                if (s.type == MeterType.LIGHT) "光照(lux)" else "响度(dB)",
                fmt.format(Date(s.startTime)),
                fmt.format(Date(s.endTime)),
                String.format(Locale.getDefault(), "%.1f", s.durationMillis / 1000.0),
                String.format(Locale.getDefault(), "%.2f", s.min),
                String.format(Locale.getDefault(), "%.2f", s.max),
                String.format(Locale.getDefault(), "%.2f", s.avg),
                s.count.toString()
            ).joinToString(",")
            writer.write(row)
            writer.newLine()
        }
        writer.flush()
    }

    private fun sessionToJson(s: MeterSession) = JSONObject().apply {
        put("id", s.id)
        put("type", s.type.name)
        put("startTime", s.startTime)
        put("endTime", s.endTime)
        put("min", s.min.toDouble())
        put("max", s.max.toDouble())
        put("avg", s.avg.toDouble())
        put("count", s.count)
    }

    private fun jsonToSession(o: JSONObject): MeterSession? = try {
        MeterSession(
            id = o.getLong("id"),
            type = MeterType.valueOf(o.getString("type")),
            startTime = o.getLong("startTime"),
            endTime = o.getLong("endTime"),
            min = o.getDouble("min").toFloat(),
            max = o.getDouble("max").toFloat(),
            avg = o.getDouble("avg").toFloat(),
            count = o.getInt("count")
        )
    } catch (e: Exception) {
        null
    }
}
