package com.workbuddy.luxsoundmeter

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.coerceIn
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * 通过麦克风采集声音并计算等效分贝值。
 *
 * 说明：手机麦克风未做声学校准，这里的分贝是「相对估算值」（dBFS + 经验偏移），
 * 适合比较环境响度变化，不能作为专业声级计的法律/计量依据。
 */
class SoundMeter(private val onLevel: (Float) -> Unit) {

    companion object {
        private const val SAMPLE_RATE = 44_100
        private const val CALIBRATION_OFFSET = 100.0
        private const val UPDATE_INTERVAL_MS = 80L
    }

    private var audioRecord: AudioRecord? = null
    private var readerThread: Thread? = null

    @Volatile
    private var running = false

    val isRunning: Boolean get() = running

    /** 启动采集，返回是否成功 */
    fun start(): Boolean {
        if (running) return true

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2
            )
        } catch (e: SecurityException) {
            return false
        } catch (e: IllegalArgumentException) {
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        audioRecord = record
        running = true
        try {
            record.startRecording()
        } catch (e: IllegalStateException) {
            record.release()
            audioRecord = null
            running = false
            return false
        }

        readerThread = Thread {
            val buffer = ShortArray(minBuffer)
            while (running) {
                val read = try {
                    record.read(buffer, 0, buffer.size)
                } catch (e: IllegalStateException) {
                    -1
                }

                if (read > 0) {
                    var sumSquares = 0.0
                    for (i in 0 until read) {
                        val normalized = buffer[i].toDouble() / 32768.0
                        sumSquares += normalized * normalized
                    }
                    val rms = sqrt(sumSquares / read)
                    val db = (20.0 * log10(rms.coerceAtLeast(1e-7)) + CALIBRATION_OFFSET)
                        .coerceIn(0.0, 120.0)
                    onLevel(db.toFloat())
                }

                try {
                    Thread.sleep(UPDATE_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    break
                }
            }
        }.apply {
            name = "SoundMeterReader"
            isDaemon = true
            start()
        }

        return true
    }

    /** 停止采集并释放资源 */
    fun stop() {
        running = false
        readerThread?.interrupt()
        readerThread = null
        audioRecord?.let { record ->
            try {
                if (record.state == AudioRecord.STATE_INITIALIZED) record.stop()
            } catch (_: IllegalStateException) {
            }
            record.release()
        }
        audioRecord = null
    }
}
