package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.service.AudioSourceType
import com.example.utils.NetworkUtils

@Composable
fun SenderScreen(
    targetIp: String,
    isTransmitting: Boolean,
    errorMessage: String?,
    audioSourceType: AudioSourceType,
    onIpChange: (String) -> Unit,
    onBroadcastClick: () -> Unit,
    onAudioSourceChange: (AudioSourceType) -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isValidIp = NetworkUtils.isValidIpList(targetIp)

    val statusColor by animateColorAsState(
        targetValue = when {
            isTransmitting -> Color(0xFF10B981)
            errorMessage != null -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outline
        },
        label = "senderStatusColor"
    )

    val statusText = when {
        isTransmitting && audioSourceType == AudioSourceType.MICROPHONE -> "A transmitir voz"
        isTransmitting -> "A transmitir áudio"
        errorMessage != null -> "Erro de ligação"
        else -> "Pronto"
    }

    val sourceOptions = listOf(
        SegmentedOption(
            value = AudioSourceType.SYSTEM_AUDIO,
            label = "Sistema",
            icon = Icons.Rounded.Speaker,
            testTag = "source_system_option"
        ),
        SegmentedOption(
            value = AudioSourceType.MICROPHONE,
            label = "Microfone",
            icon = Icons.Rounded.Mic,
            testTag = "source_mic_option"
        )
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopUnderlineTabs(
                options = sourceOptions,
                selectedValue = audioSourceType,
                enabled = !isTransmitting,
                onSelect = onAudioSourceChange,
                modifier = Modifier.widthIn(max = if (isWideScreen) 760.dp else 420.dp)
            )

            Box(
                modifier = Modifier
                    .widthIn(max = if (isWideScreen) 760.dp else 420.dp)
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
            ) {
                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            IpAddressField(
                                ip = targetIp,
                                placeholder = "IP(s) do receptor (ex: 192.168.1.15)",
                                isValidIp = isValidIp,
                                enabled = !isTransmitting,
                                testTag = "target_ip_input",
                                context = context,
                                onIpChange = onIpChange,
                                onBroadcastClick = onBroadcastClick,
                                keyboardType = KeyboardType.Ascii
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            StudioActionButton(
                                isActive = isTransmitting,
                                isEnabled = isValidIp,
                                idleLabel = "Emitir",
                                pulseColor = Color(0xFF10B981),
                                testTag = if (isTransmitting) "stop_sender_button" else "start_sender_button",
                                onClick = { if (isTransmitting) onStopClick() else onStartClick() }
                            )
                            StatusPill(
                                statusColor = statusColor,
                                statusText = statusText,
                                errorMessage = errorMessage
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        IpAddressField(
                            ip = targetIp,
                            placeholder = "IP(s) do receptor (ex: 192.168.1.15)",
                            isValidIp = isValidIp,
                            enabled = !isTransmitting,
                            testTag = "target_ip_input",
                            context = context,
                            onIpChange = onIpChange,
                            onBroadcastClick = onBroadcastClick,
                            keyboardType = KeyboardType.Ascii
                        )

                        StudioActionButton(
                            isActive = isTransmitting,
                            isEnabled = isValidIp,
                            idleLabel = "Emitir",
                            pulseColor = Color(0xFF10B981),
                            testTag = if (isTransmitting) "stop_sender_button" else "start_sender_button",
                            onClick = { if (isTransmitting) onStopClick() else onStartClick() },
                            modifier = Modifier.padding(top = 4.dp)
                        )

                        StatusPill(
                            statusColor = statusColor,
                            statusText = statusText,
                            errorMessage = errorMessage
                        )
                    }
                }
            }
        }
    }
}
