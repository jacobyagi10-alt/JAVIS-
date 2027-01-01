package com.javis.assistant

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.StorageService
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class WakeWordForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.javis.assistant.action.START_WAKE"
        const val ACTION_STOP = "com.javis.assistant.action.STOP_WAKE"
        const val NOTIF_ID = 9001
        @Volatile var isRunning = false
        @Volatile var isSpeakingNow = false
        var onCommandCaptured: ((String) -> Unit)? = null
    }

    private var workerThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var model: Model? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification())
                if (!isRunning) startListening()
                return START_STICKY
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, JavisApp.CHANNEL_WAKE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JAVIS")
            .setContentText("JAVIS listening for Hey JAVIS")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun startListening() {
        isRunning = true
        workerThread = Thread {
            try {
                if (model == null) {
                    StorageService.unpack(
                        this,
                        "vosk-model-small-en-us",
                        "model",
                        { unpacked -> model = unpacked },
                        { _ -> }
                    )
                    var waits = 0
                    while (model == null && isRunning && waits < 80) {
                        Thread.sleep(100)
                        waits++
                    }
                }
                val loadedModel = model ?: return@Thread

                val sampleRate = 16000
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, 4096)
                )
                audioRecord = recorder
                recorder.startRecording()

                val wakeRecognizer = Recognizer(loadedModel, sampleRate.toFloat(), "[\"hey javis\", \"hey jarvis\", \"[unk]\"]")
                val buf = ShortArray(2048)

                while (isRunning) {
                    if (isSpeakingNow) {
                        Thread.sleep(150)
                        continue
                    }
                    val read = recorder.read(buf, 0, buf.size)
                    if (read <= 0) continue

                    val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    byteBuf.asShortBuffer().put(buf, 0, read)
                    val bytes = byteBuf.array()

                    val triggered = if (wakeRecognizer.acceptWaveForm(bytes, bytes.size)) {
                        wakeRecognizer.result.contains("javis", ignoreCase = true) ||
                            wakeRecognizer.result.contains("jarvis", ignoreCase = true)
                    } else {
                        wakeRecognizer.partialResult.contains("javis", ignoreCase = true) ||
                            wakeRecognizer.partialResult.contains("jarvis", ignoreCase = true)
                    }

                    if (triggered) {
                        wakeRecognizer.reset()
                        onWakeDetected(recorder, sampleRate, loadedModel)
                    }
                }

                recorder.stop()
                recorder.release()
                wakeRecognizer.close()
            } catch (_: Exception) {
            } finally {
                isRunning = false
            }
        }.apply { start() }
    }

    private fun onWakeDetected(recorder: AudioRecord, sampleRate: Int, loadedModel: Model) {
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vib?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 160)
            Thread.sleep(180)
            tg.release()
        } catch (_: Exception) {}

        val cmdRecognizer = Recognizer(loadedModel, sampleRate.toFloat())
        val pcmOut = ByteArrayOutputStream()
        val buf = ShortArray(2048)
        val startMs = System.currentTimeMillis()
        var lastVoiceMs = startMs
        var heardSpeech = false

        while (isRunning && (System.currentTimeMillis() - startMs) < 15000L) {
            val read = recorder.read(buf, 0, buf.size)
            if (read <= 0) continue
            val rms = computeRms(buf, read)
            if (rms > 450.0) {
                heardSpeech = true
                lastVoiceMs = System.currentTimeMillis()
            }
            val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
            byteBuf.asShortBuffer().put(buf, 0, read)
            val bytes = byteBuf.array()
            pcmOut.write(bytes)
            cmdRecognizer.acceptWaveForm(bytes, bytes.size)

            if (heardSpeech && (System.currentTimeMillis() - lastVoiceMs) > 1300L) {
                break
            }
        }

        val finalJson = cmdRecognizer.finalResult
        cmdRecognizer.close()
        val text = extractTextFromVoskJson(finalJson)
        if (text.isNotBlank()) {
            val wavFile = File(cacheDir, "javis_cmd.wav")
            writeWav(wavFile, pcmOut.toByteArray(), sampleRate)
            onCommandCaptured?.invoke(text)
        }
    }

    private fun computeRms(buf: ShortArray, count: Int): Double {
        var sum = 0.0
        for (i in 0 until count) {
            val v = buf[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / count)
    }

    private fun extractTextFromVoskJson(json: String): String {
        val idx = json.indexOf("\"text\"")
        if (idx < 0) return ""
        val colon = json.indexOf(':', idx)
        val q1 = json.indexOf('"', colon + 1)
        val q2 = json.indexOf('"', q1 + 1)
        return if (q1 >= 0 && q2 > q1) json.substring(q1 + 1, q2).trim() else ""
    }

    @Throws(IOException::class)
    private fun writeWav(outFile: File, pcmData: ByteArray, sampleRate: Int) {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeInt(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        writeInt(header, 16, 16)
        writeShort(header, 20, 1)
        writeShort(header, 22, 1)
        writeInt(header, 24, sampleRate)
        writeInt(header, 28, byteRate)
        writeShort(header, 32, 2)
        writeShort(header, 34, 16)
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        writeInt(header, 40, pcmData.size)
        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmData)
        }
    }

    private fun writeInt(b: ByteArray, offset: Int, v: Int) {
        b[offset] = (v and 0xff).toByte()
        b[offset + 1] = ((v shr 8) and 0xff).toByte()
        b[offset + 2] = ((v shr 16) and 0xff).toByte()
        b[offset + 3] = ((v shr 24) and 0xff).toByte()
    }

    private fun writeShort(b: ByteArray, offset: Int, v: Int) {
        b[offset] = (v and 0xff).toByte()
        b[offset + 1] = ((v shr 8) and 0xff).toByte()
    }

    private fun stopListening() {
        isRunning = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }
}
