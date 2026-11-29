package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.AudioSourceType
import com.example.utils.NetworkUtils

@Composable
fun SenderScreen(
    targetIp: String,
    isTransmitting: Boolean,
    errorMessage: String?,
    audioSourceType: AudioSourceType,
    onIpChange: (String) -> Unit,
    onAudioSourceChange: (AudioSourceType) -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isValidIp = NetworkUtils.isValidIpAddress(targetIp)

    val statusColor by animateColorAsState(
        targetValue = when {
            isTransmitting -> Color(0xFF10B981)
            errorMessage != null -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outline
        },
        label = "senderStatusColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isTransmitting) 1.12f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWideScreen = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = if (isWideScreen) 760.dp else 400.dp)
                    .fillMaxWidth()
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
                            AudioSourceSelector(
                                audioSourceType = audioSourceType,
                                isTransmitting = isTransmitting,
                                onAudioSourceChange = onAudioSourceChange
                            )
                            IpInputField(
                                targetIp = targetIp,
                                isValidIp = isValidIp,
                                isTransmitting = isTransmitting,
                                onIpChange = onIpChange,
                                context = context
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SenderActionButton(
                                isTransmitting = isTransmitting,
                                isValidIp = isValidIp,
                                pulseScale = pulseScale,
                                onStartClick = onStartClick,
                                onStopClick = onStopClick
                            )
                            SenderStatusText(
                                statusColor = statusColor,
                                isTransmitting = isTransmitting,
                                audioSourceType = audioSourceType,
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
                        AudioSourceSelector(
                            audioSourceType = audioSourceType,
                            isTransmitting = isTransmitting,
                            onAudioSourceChange = onAudioSourceChange
                        )

                        IpInputField(
                            targetIp = targetIp,
                            isValidIp = isValidIp,
                            isTransmitting = isTransmitting,
                            onIpChange = onIpChange,
                            context = context
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        SenderActionButton(
                            isTransmitting = isTransmitting,
                            isValidIp = isValidIp,
                            pulseScale = pulseScale,
                            onStartClick = onStartClick,
                            onStopClick = onStopClick
                        )

                        SenderStatusText(
                            statusColor = statusColor,
                            isTransmitting = isTransmitting,
                            audioSourceType = audioSourceType,
                            errorMessage = errorMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSourceSelector(
    audioSourceType: AudioSourceType,
    isTransmitting: Boolean,
    onAudioSourceChange: (AudioSourceType) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(3.dp)
    ) {
        val isSystem = audioSourceType == AudioSourceType.SYSTEM_AUDIO
        SourceOption(
            label = "Sistema",
            selected = isSystem,
            enabled = !isTransmitting,
            onClick = { onAudioSourceChange(AudioSourceType.SYSTEM_AUDIO) },
            modifier = Modifier
                .weight(1f)
                .testTag("source_system_option")
        )
        SourceOption(
            label = "Microfone",
            selected = !isSystem,
            enabled = !isTransmitting,
            onClick = { onAudioSourceChange(AudioSourceType.MICROPHONE) },
            modifier = Modifier
                .weight(1f)
                .testTag("source_mic_option")
        )
    }
}

@Composable
private fun SourceOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "sourceBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "sourceText"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor
        )
    }
}

@Composable
private fun IpInputField(
    targetIp: String,
    isValidIp: Boolean,
    isTransmitting: Boolean,
    onIpChange: (String) -> Unit,
    context: Context
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextField(
            value = targetIp,
            onValueChange = onIpChange,
            placeholder = {
                Text(
                    text = "IP do receptor (ex: 192.168.1.15)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 15.sp
                )
            },
            enabled = !isTransmitting,
            isError = targetIp.isNotEmpty() && !isValidIp,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            trailingIcon = {
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clipData = clipboard.primaryClip
                        if (clipData != null && clipData.itemCount > 0) {
                            val pasted = clipData.getItemAt(0).text.toString().trim()
                            onIpChange(pasted)
                            Toast.makeText(context, "IP colado", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isTransmitting
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = "Colar IP",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("target_ip_input")
        )

        if (targetIp.isNotEmpty() && !isValidIp) {
            Text(
                text = "IP inválido",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp)
            )
        }
    }
}

@Composable
private fun SenderActionButton(
    isTransmitting: Boolean,
    isValidIp: Boolean,
    pulseScale: Float,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(144.dp)
    ) {
        if (isTransmitting) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981).copy(alpha = 0.14f))
            )
        }

        Surface(
            onClick = { if (isTransmitting) onStopClick() else onStartClick() },
            enabled = isTransmitting || isValidIp,
            shape = CircleShape,
            color = when {
                isTransmitting -> MaterialTheme.colorScheme.error
                isValidIp -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier
                .size(108.dp)
                .testTag(if (isTransmitting) "stop_sender_button" else "start_sender_button")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val contentColor = if (isTransmitting || isValidIp) {
                    Color.White
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                }
                Icon(
                    imageVector = if (isTransmitting) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isTransmitting) "Parar" else "Emitir",
                    tint = contentColor,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isTransmitting) "Parar" else "Emitir",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun SenderStatusText(
    statusColor: Color,
    isTransmitting: Boolean,
    audioSourceType: AudioSourceType,
    errorMessage: String?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    isTransmitting && audioSourceType == AudioSourceType.MICROPHONE -> "A transmitir voz"
                    isTransmitting -> "A transmitir áudio"
                    errorMessage != null -> "Erro de ligação"
                    else -> "Pronto"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}
