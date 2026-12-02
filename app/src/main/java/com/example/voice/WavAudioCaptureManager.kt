package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Unified 16kHz Mono PCM AudioRecord manager with RMS amplitude metering,
 * VAD silence auto-stop detection, long-speech chunking, and automatic temp buffer cleanup.
 */
class WavAudioCaptureManager(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val SILENCE_THRESHOLD_RMS = 0.025f
        private const val AUTO_STOP_SILENCE_MS = 2300L
        private const val MIN_SPEECH_BEFORE_AUTO_STOP_MS = 1200L
        private const val CHUNK_CALLBACK_BYTES = SAMPLE_RATE * 2 * 4 // Every ~4s for partial chunk transcription
    }

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private val pcmBuffer = ByteArrayOutputStream()
    private val chunkBuffer = ByteArrayOutputStream()
    private var lastSavedTempFile: File? = null

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun startCapture(
        scope: CoroutineScope,
        onAudioLevel: (Float) -> Unit,
        onChunkReady: suspend (File) -> Unit,
        onSilenceAutoStop: () -> Unit,
        onCaptureError: (String) -> Unit
    ) {
        stopInternalOnly()
        if (!hasRecordPermission()) {
            onCaptureError("يرجى منح إذن الميكروفون للتسجيل الصوتي")
            return
        }

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            .coerceAtLeast(SAMPLE_RATE / 4)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                minBuf * 2
            )
        } catch (e: SecurityException) {
            onCaptureError("تعذر فتح الميكروفون: ${e.localizedMessage}")
            return
        } catch (e: Exception) {
            onCaptureError("الميكروفون غير متاح حالياً: ${e.localizedMessage}")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            onCaptureError("تعذر تهيئة الميكروفون بمعدل 16kHz")
            return
        }

        audioRecord = recorder
        pcmBuffer.reset()
        chunkBuffer.reset()

        recordJob = scope.launch(Dispatchers.IO) {
            val readBuf = ShortArray(1024)
            val byteBuf = ByteArray(readBuf.size * 2)
            var speechDetected = false
            var startedMs = System.currentTimeMillis()
            var lastVoiceMs = startedMs

            try {
                recorder.startRecording()
                while (isActive) {
                    val readCount = recorder.read(readBuf, 0, readBuf.size)
                    if (readCount <= 0) continue

                    var sumSq = 0.0
                    for (i in 0 until readCount) {
                        val s = readBuf[i].toInt()
                        val norm = s / 32768.0
                        sumSq += norm * norm
                        byteBuf[i * 2] = (s and 0xFF).toByte()
                        byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    val rms = sqrt(sumSq / readCount).toFloat().coerceIn(0f, 1f)
                    val visualLevel = (rms * 4.2f).coerceIn(0f, 1f)
                    onAudioLevel(visualLevel)

                    synchronized(pcmBuffer) {
                        pcmBuffer.write(byteBuf, 0, readCount * 2)
                    }
                    chunkBuffer.write(byteBuf, 0, readCount * 2)

                    val now = System.currentTimeMillis()
                    if (rms >= SILENCE_THRESHOLD_RMS) {
                        speechDetected = true
                        lastVoiceMs = now
                    }

                    // Emit rolling chunk for long audio without blocking recording
                    if (chunkBuffer.size() >= CHUNK_CALLBACK_BYTES) {
                        val chunkBytes = chunkBuffer.toByteArray()
                        chunkBuffer.reset()
                        val tempChunk = writeTempWav(chunkBytes, "voice_chunk_${now}.wav")
                        onChunkReady(tempChunk)
                    }

                    // VAD automatic end-of-speech trigger
                    if (speechDetected &&
                        (now - startedMs) >= MIN_SPEECH_BEFORE_AUTO_STOP_MS &&
                        (now - lastVoiceMs) >= AUTO_STOP_SILENCE_MS
                    ) {
                        onSilenceAutoStop()
                        break
                    }
                }
            } catch (e: Exception) {
                onCaptureError("انقطع التسجيل الصوتي: ${e.localizedMessage}")
            } finally {
                onAudioLevel(0f)
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                if (audioRecord === recorder) audioRecord = null
            }
        }
    }

    fun finishCaptureAndWriteWav(keepCopyInConsentDir: Boolean = false): File? {
        stopInternalOnly()
        val bytes = synchronized(pcmBuffer) {
            val b = pcmBuffer.toByteArray()
            pcmBuffer.reset()
            b
        }
        if (bytes.size < SAMPLE_RATE / 2) return null // Less than 0.25s audio
        val wav = writeTempWav(bytes, "mamo_voice_input.wav")
        if (keepCopyInConsentDir) {
            val savedDir = File(context.filesDir, "voice_recordings").apply { mkdirs() }
            val archived = File(savedDir, "cmd_${System.currentTimeMillis()}.wav")
            runCatching { wav.copyTo(archived, overwrite = true) }
        }
        lastSavedTempFile = wav
        return wav
    }

    fun discardAndCleanTempFiles() {
        stopInternalOnly()
        synchronized(pcmBuffer) { pcmBuffer.reset() }
        chunkBuffer.reset()
        runCatching { lastSavedTempFile?.delete() }
        context.cacheDir?.listFiles { f -> f.name.startsWith("voice_chunk_") || f.name == "mamo_voice_input.wav" }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun stopInternalOnly() {
        recordJob?.cancel()
        recordJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun writeTempWav(pcmBytes: ByteArray, fileName: String): File {
        val outFile = File(context.cacheDir, fileName)
        FileOutputStream(outFile).use { fos ->
            val header = buildWavHeader(pcmBytes.size, SAMPLE_RATE, 1, 16)
            fos.write(header)
            fos.write(pcmBytes)
        }
        return outFile
    }

    private fun buildWavHeader(
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val totalDataLen = pcmDataSize + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmDataSize)
        }.array()
    }
}
