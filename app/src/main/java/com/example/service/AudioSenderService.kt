package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioConstants
import com.example.utils.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import kotlin.math.sin

enum class AudioSourceType {
    SYSTEM_AUDIO, MICROPHONE
}

/**
 * Serviço em primeiro plano responsável por capturar o áudio do microfone ou do sistema
 * através da classe AudioRecord e transmiti-lo em tempo real via pacotes UDP.
 */
class AudioSenderService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var captureJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var audioRecord: AudioRecord? = null
    private var datagramSocket: DatagramSocket? = null

    companion object {
        private const val TAG = "AudioSenderService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "audio_bridge_sender_channel"

        private val _isTransmitting = MutableStateFlow(false)
        val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

        private val _audioPeakLevel = MutableStateFlow(0f)
        val audioPeakLevel: StateFlow<Float> = _audioPeakLevel.asStateFlow()

        private val _packetsSentCount = MutableStateFlow(0L)
        val packetsSentCount: StateFlow<Long> = _packetsSentCount.asStateFlow()

        private val _errorMessage = MutableStateFlow<String?>(null)
        val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

        private val _isTestToneEnabled = MutableStateFlow(false)
        val isTestToneEnabled: StateFlow<Boolean> = _isTestToneEnabled.asStateFlow()

        private val _audioSourceType = MutableStateFlow(AudioSourceType.SYSTEM_AUDIO)
        val audioSourceType: StateFlow<AudioSourceType> = _audioSourceType.asStateFlow()

        private val _isMuted = MutableStateFlow(false)
        val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

        fun setTestToneEnabled(enabled: Boolean) {
            _isTestToneEnabled.value = enabled
        }

        fun setAudioSourceType(type: AudioSourceType) {
            _audioSourceType.value = type
        }

        fun setMuted(muted: Boolean) {
            _isMuted.value = muted
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == AudioConstants.ACTION_STOP_SENDER) {
            stopTransmission()
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == AudioConstants.ACTION_TOGGLE_MUTE_SENDER) {
            _isMuted.value = !_isMuted.value
            updateNotification()
            return START_STICKY
        }

        if (action == AudioConstants.ACTION_START_SENDER) {
            val sourceName = intent.getStringExtra(AudioConstants.EXTRA_AUDIO_SOURCE)
            if (sourceName != null) {
                runCatching { AudioSourceType.valueOf(sourceName) }.getOrNull()?.let {
                    _audioSourceType.value = it
                }
            }

            val resultCode = intent.getIntExtra(AudioConstants.EXTRA_RESULT_CODE, -1)
            @Suppress("DEPRECATION")
            val resultData = intent.getParcelableExtra<Intent>(AudioConstants.EXTRA_RESULT_DATA)
            val targetIp = intent.getStringExtra(AudioConstants.EXTRA_TARGET_IP)?.trim() ?: ""
            val targetPort = intent.getIntExtra(AudioConstants.EXTRA_TARGET_PORT, AudioConstants.DEFAULT_PORT)

            if (targetIp.isBlank()) {
                _errorMessage.value = "Endereço IP inválido."
                stopSelf()
                return START_NOT_STICKY
            }

            _isMuted.value = false
            startForegroundServiceNotification(_audioSourceType.value)
            startAudioCaptureAndStream(resultCode, resultData, targetIp, targetPort, _audioSourceType.value)
        }

        return START_STICKY
    }

    private fun startForegroundServiceNotification(sourceType: AudioSourceType) {
        val notification = createNotification(buildStatusText(sourceType, _isMuted.value))

        if (sourceType == AudioSourceType.MICROPHONE) {
            // No Android 11+ (API 30+), declara explicitamente o tipo microfone; no Android 10 usa notificação padrão
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildStatusText(sourceType: AudioSourceType, muted: Boolean): String {
        return when {
            muted -> "Emissão silenciada"
            sourceType == AudioSourceType.MICROPHONE -> "Microfone em directo"
            else -> "Transmissão de áudio activa"
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            NOTIFICATION_ID,
            createNotification(buildStatusText(_audioSourceType.value, _isMuted.value))
        )
    }

    private fun createNotification(contentText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mutePendingIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, AudioSenderService::class.java).apply {
                action = AudioConstants.ACTION_TOGGLE_MUTE_SENDER
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, AudioSenderService::class.java).apply {
                action = AudioConstants.ACTION_STOP_SENDER
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muted = _isMuted.value
        val muteLabel = if (muted) getString(R.string.action_unmute) else getString(R.string.action_mute)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AudioBridge (Emissor)")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openAppIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, muteLabel, mutePendingIntent)
            .addAction(0, getString(R.string.action_stop), stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Transmissão de Áudio em Directo",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * Inicializa o AudioRecord para captura estável do microfone em tempo real,
     * configurando o buffer de streaming e aplicando fallback automático de Estéreo para Mono.
     */
    @SuppressLint("MissingPermission")
    private fun createMicrophoneAudioRecord(): Pair<AudioRecord?, Boolean> {
        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            _errorMessage.value = "Permissão RECORD_AUDIO não concedida."
            return Pair(null, false)
        }

        // 1. Tenta captura em Mono primeiro (mais estável e nativo para microfones Android), depois Estéreo se desejado;
        // aqui tentamos Estéreo e caímos para Mono, ou Mono diretamente para máxima estabilidade em streaming de voz.
        // Usar Mono primeiro garante menor latência de hardware e compatibilidade universal em todos os dispositivos.
        val configs = listOf(
            Pair(AudioFormat.CHANNEL_IN_MONO, true),
            Pair(AudioFormat.CHANNEL_IN_STEREO, false)
        )

        for ((channelMask, isMono) in configs) {
            try {
                val minBuffer = AudioRecord.getMinBufferSize(
                    AudioConstants.SAMPLE_RATE,
                    channelMask,
                    AudioConstants.AUDIO_FORMAT
                )
                if (minBuffer <= 0) continue

                // Buffer dimensionado para múltiplos de pacotes de 20ms, evitando falhas e jitter na captura
                val frameBytes = if (isMono) AudioConstants.PAYLOAD_SIZE_BYTES / 2 else AudioConstants.PAYLOAD_SIZE_BYTES
                val bufferSize = maxOf(minBuffer * 2, frameBytes * 6)

                val record = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioConstants.AUDIO_FORMAT)
                            .setSampleRate(AudioConstants.SAMPLE_RATE)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .build()

                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    Log.d(TAG, "AudioRecord do microfone inicializado (isMono=$isMono, buffer=$bufferSize bytes)")
                    return Pair(record, isMono)
                }
                record.release()
            } catch (e: Exception) {
                Log.w(TAG, "Falha ao inicializar AudioRecord (isMono=$isMono): ${e.message}")
            }
        }

        return Pair(null, false)
    }

    @SuppressLint("MissingPermission")
    private fun startAudioCaptureAndStream(
        resultCode: Int,
        resultData: Intent?,
        targetIp: String,
        targetPort: Int,
        sourceType: AudioSourceType
    ) {
        captureJob?.cancel()
        _errorMessage.value = null
        _packetsSentCount.value = 0L

        captureJob = serviceScope.launch {
            try {
                var isMonoCapture = false
                val record: AudioRecord?

                if (sourceType == AudioSourceType.MICROPHONE) {
                    val micPair = createMicrophoneAudioRecord()
                    record = micPair.first
                    isMonoCapture = micPair.second

                    if (record == null) {
                        if (_errorMessage.value == null) {
                            _errorMessage.value = "Não foi possível inicializar o microfone."
                        }
                        stopSelf()
                        return@launch
                    }
                } else {
                    if (resultData == null || resultCode != -1) {
                        _errorMessage.value = "Permissão de captura de áudio do sistema necessária."
                        stopSelf()
                        return@launch
                    }

                    val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    val projection = projectionManager.getMediaProjection(resultCode, resultData)
                    mediaProjection = projection

                    if (projection == null) {
                        _errorMessage.value = "Falha ao obter MediaProjection."
                        stopSelf()
                        return@launch
                    }

                    val callback = object : MediaProjection.Callback() {
                        override fun onStop() {
                            stopTransmission()
                        }
                    }
                    projectionCallback = callback
                    projection.registerCallback(callback, Handler(Looper.getMainLooper()))

                    val minBufferSize = AudioRecord.getMinBufferSize(
                        AudioConstants.SAMPLE_RATE,
                        AudioConstants.CHANNEL_CONFIG_IN,
                        AudioConstants.AUDIO_FORMAT
                    )
                    val bufferSize = maxOf(minBufferSize * 2, AudioConstants.PAYLOAD_SIZE_BYTES * 6)

                    val configBuilder = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)

                    record = AudioRecord.Builder()
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioConstants.AUDIO_FORMAT)
                                .setSampleRate(AudioConstants.SAMPLE_RATE)
                                .setChannelMask(AudioConstants.CHANNEL_CONFIG_IN)
                                .build()
                        )
                        .setBufferSizeInBytes(bufferSize)
                        .setAudioPlaybackCaptureConfig(configBuilder.build())
                        .build()
                }

                audioRecord = record

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    _errorMessage.value = "Erro ao inicializar AudioRecord."
                    stopSelf()
                    return@launch
                }

                val targetIps = NetworkUtils.parseIpList(targetIp)
                if (targetIps.isEmpty()) {
                    _errorMessage.value = "Endereço IP inválido."
                    stopSelf()
                    return@launch
                }

                val socket = DatagramSocket().apply {
                    sendBufferSize = 1024 * 1024
                    broadcast = true
                }
                datagramSocket = socket
                val targetAddresses = targetIps.map { InetAddress.getByName(it) }

                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _errorMessage.value = "O microfone está ocupado ou indisponível."
                    stopSelf()
                    return@launch
                }

                _isTransmitting.value = true
                AudioBridgeTileService.requestTileRefresh(this@AudioSenderService)

                val payloadBuffer = ByteArray(AudioConstants.PAYLOAD_SIZE_BYTES)
                val monoReadBuffer = if (isMonoCapture) ByteArray(AudioConstants.PAYLOAD_SIZE_BYTES / 2) else ByteArray(0)
                val packetBuffer = ByteArray(AudioConstants.PACKET_SIZE_BYTES)
                var sequenceNumber = 0
                var totalSent = 0L

                var toneSampleIndex = 0.0
                val toneFrequency = 440.0
                val toneSampleRate = AudioConstants.SAMPLE_RATE.toDouble()

                while (_isTransmitting.value) {
                    var bytesRead = 0

                    if (_isTestToneEnabled.value) {
                        var i = 0
                        while (i < payloadBuffer.size - 3) {
                            val sampleVal = (sin(2.0 * Math.PI * toneFrequency * toneSampleIndex / toneSampleRate) * 16000.0).toInt()
                            toneSampleIndex += 1.0

                            payloadBuffer[i] = (sampleVal and 0xFF).toByte()
                            payloadBuffer[i + 1] = ((sampleVal shr 8) and 0xFF).toByte()
                            payloadBuffer[i + 2] = (sampleVal and 0xFF).toByte()
                            payloadBuffer[i + 3] = ((sampleVal shr 8) and 0xFF).toByte()

                            i += 4
                        }
                        bytesRead = payloadBuffer.size
                        Thread.sleep(AudioConstants.DURATION_MS_PER_PACKET.toLong())
                    } else if (isMonoCapture) {
                        // Leitura bloqueante para garantir blocos completos e estáveis de 20ms do microfone
                        val readResult = record.read(monoReadBuffer, 0, monoReadBuffer.size, AudioRecord.READ_BLOCKING)
                        if (readResult > 0) {
                            var monoIdx = 0
                            var stereoIdx = 0
                            while (monoIdx < readResult - 1 && stereoIdx < payloadBuffer.size - 3) {
                                val b1 = monoReadBuffer[monoIdx]
                                val b2 = monoReadBuffer[monoIdx + 1]

                                // Converte Mono para Estéreo mantendo compatibilidade com o Receptor
                                payloadBuffer[stereoIdx] = b1
                                payloadBuffer[stereoIdx + 1] = b2
                                payloadBuffer[stereoIdx + 2] = b1
                                payloadBuffer[stereoIdx + 3] = b2

                                monoIdx += 2
                                stereoIdx += 4
                            }
                            bytesRead = stereoIdx
                        } else if (readResult < 0) {
                            Log.e(TAG, "Erro na leitura do AudioRecord (Mono): $readResult")
                            _errorMessage.value = "Falha na captura do microfone (código $readResult)."
                            break
                        }
                    } else {
                        val readResult = record.read(payloadBuffer, 0, payloadBuffer.size, AudioRecord.READ_BLOCKING)
                        if (readResult > 0) {
                            bytesRead = readResult
                        } else if (readResult < 0) {
                            Log.e(TAG, "Erro na leitura do AudioRecord (Estéreo): $readResult")
                            _errorMessage.value = "Falha na captura de áudio (código $readResult)."
                            break
                        }
                    }

                    if (bytesRead > 0) {
                        if (_isMuted.value) {
                            payloadBuffer.fill(0, 0, bytesRead)
                        }
                        calculateAudioPeak(payloadBuffer, bytesRead)

                        val timestampMs = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
                        ByteBuffer.wrap(packetBuffer, 0, 4).putInt(sequenceNumber++)
                        ByteBuffer.wrap(packetBuffer, 4, 4).putInt(timestampMs)

                        System.arraycopy(payloadBuffer, 0, packetBuffer, AudioConstants.HEADER_SIZE_BYTES, bytesRead)

                        val packetLength = AudioConstants.HEADER_SIZE_BYTES + bytesRead
                        for (address in targetAddresses) {
                            val datagramPacket = DatagramPacket(
                                packetBuffer,
                                packetLength,
                                address,
                                targetPort
                            )
                            socket.send(datagramPacket)
                        }
                        totalSent++
                        _packetsSentCount.value = totalSent
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "Erro na transmissão de áudio", e)
                if (_isTransmitting.value) {
                    _errorMessage.value = "Erro na transmissão: ${e.localizedMessage}"
                }
            } finally {
                cleanupResources()
            }
        }
    }

    private fun calculateAudioPeak(buffer: ByteArray, readSize: Int) {
        var maxAmplitude = 0
        var i = 0
        while (i < readSize - 1) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val absSample = Math.abs(sample.toShort().toInt())
            if (absSample > maxAmplitude) {
                maxAmplitude = absSample
            }
            i += 2
        }
        _audioPeakLevel.value = (maxAmplitude / 32768f).coerceIn(0f, 1f)
    }

    private fun stopTransmission() {
        _isTransmitting.value = false
        cleanupResources()
        captureJob?.cancel()
        captureJob = null
    }

    @Synchronized
    private fun cleanupResources() {
        try {
            audioRecord?.let {
                if (it.state == AudioRecord.STATE_INITIALIZED && it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao libertar AudioRecord", e)
        }
        audioRecord = null

        try {
            projectionCallback?.let { mediaProjection?.unregisterCallback(it) }
            mediaProjection?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao libertar MediaProjection", e)
        }
        mediaProjection = null
        projectionCallback = null

        try {
            datagramSocket?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao fechar DatagramSocket", e)
        }
        datagramSocket = null

        _isTransmitting.value = false
        _isMuted.value = false
        _audioPeakLevel.value = 0f
        AudioBridgeTileService.requestTileRefresh(this)
    }

    override fun onDestroy() {
        stopTransmission()
        serviceScope.cancel()
        super.onDestroy()
    }
}
