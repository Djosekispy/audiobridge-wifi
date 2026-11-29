package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.utils.NetworkUtils
import com.example.viewmodel.ReceiverSourceType

@Composable
fun ReceiverScreen(
    localIp: String,
    receiverSourceType: ReceiverSourceType,
    pcIp: String,
    isReceiving: Boolean,
    isConnecting: Boolean,
    volume: Float,
    packetsCount: Int,
    errorMessage: String?,
    isPublicMode: Boolean,
    channelName: String,
    isAnnouncing: Boolean,
    onReceiverSourceChange: (ReceiverSourceType) -> Unit,
    onPcIpChange: (String) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPublicModeToggle: (Boolean) -> Unit,
    onChannelNameChange: (String) -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isComputerMode = receiverSourceType == ReceiverSourceType.COMPUTER
    val isValidPcIp = NetworkUtils.isValidIpAddress(pcIp)
    val isActionEnabled = isReceiving || !isComputerMode || isValidPcIp
    val isActuallyReceiving = isReceiving && packetsCount > 0

    val statusColor by animateColorAsState(
        targetValue = when {
            isActuallyReceiving -> Color(0xFF10B981)
            isReceiving || isConnecting -> Color(0xFFF59E0B)
            errorMessage != null -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outline
        },
        label = "receiverStatusColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulseReceiver")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isReceiving) 1.12f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScaleReceiver"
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
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            ReceiverSourceSelector(
                                receiverSourceType = receiverSourceType,
                                isReceiving = isReceiving,
                                onReceiverSourceChange = onReceiverSourceChange
                            )

                            if (isComputerMode) {
                                PcIpInputField(
                                    pcIp = pcIp,
                                    isValidIp = isValidPcIp,
                                    isReceiving = isReceiving,
                                    onPcIpChange = onPcIpChange,
                                    context = context
                                )
                            } else {
                                LocalIpHeader(localIp = localIp, context = context)
                            }

                            VolumeRow(volume = volume, onVolumeChange = onVolumeChange)

                            if (!isComputerMode) {
                                VisibilitySection(
                                    isPublicMode = isPublicMode,
                                    channelName = channelName,
                                    onPublicModeToggle = onPublicModeToggle,
                                    onChannelNameChange = onChannelNameChange
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ReceiverActionButton(
                                isReceiving = isReceiving,
                                isEnabled = isActionEnabled,
                                statusColor = statusColor,
                                pulseScale = pulseScale,
                                onStartClick = onStartClick,
                                onStopClick = onStopClick
                            )
                            ReceiverStatusText(
                                statusColor = statusColor,
                                isActuallyReceiving = isActuallyReceiving,
                                isConnecting = isConnecting,
                                isReceiving = isReceiving,
                                isComputerMode = isComputerMode,
                                isAnnouncing = isAnnouncing,
                                errorMessage = errorMessage
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        ReceiverSourceSelector(
                            receiverSourceType = receiverSourceType,
                            isReceiving = isReceiving,
                            onReceiverSourceChange = onReceiverSourceChange
                        )

                        if (isComputerMode) {
                            PcIpInputField(
                                pcIp = pcIp,
                                isValidIp = isValidPcIp,
                                isReceiving = isReceiving,
                                onPcIpChange = onPcIpChange,
                                context = context
                            )
                        } else {
                            LocalIpHeader(localIp = localIp, context = context)
                        }

                        ReceiverActionButton(
                            isReceiving = isReceiving,
                            isEnabled = isActionEnabled,
                            statusColor = statusColor,
                            pulseScale = pulseScale,
                            onStartClick = onStartClick,
                            onStopClick = onStopClick
                        )

                        ReceiverStatusText(
                            statusColor = statusColor,
                            isActuallyReceiving = isActuallyReceiving,
                            isConnecting = isConnecting,
                            isReceiving = isReceiving,
                            isComputerMode = isComputerMode,
                            isAnnouncing = isAnnouncing,
                            errorMessage = errorMessage
                        )

                        VolumeRow(volume = volume, onVolumeChange = onVolumeChange)

                        if (!isComputerMode) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            VisibilitySection(
                                isPublicMode = isPublicMode,
                                channelName = channelName,
                                onPublicModeToggle = onPublicModeToggle,
                                onChannelNameChange = onChannelNameChange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiverSourceSelector(
    receiverSourceType: ReceiverSourceType,
    isReceiving: Boolean,
    onReceiverSourceChange: (ReceiverSourceType) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(3.dp)
    ) {
        val isPhone = receiverSourceType == ReceiverSourceType.PHONE_NETWORK
        ReceiverSourceOption(
            label = "Telemóvel",
            selected = isPhone,
            enabled = !isReceiving,
            onClick = { onReceiverSourceChange(ReceiverSourceType.PHONE_NETWORK) },
            modifier = Modifier
                .weight(1f)
                .testTag("receiver_source_phone")
        )
        ReceiverSourceOption(
            label = "Computador",
            selected = !isPhone,
            enabled = !isReceiving,
            onClick = { onReceiverSourceChange(ReceiverSourceType.COMPUTER) },
            modifier = Modifier
                .weight(1f)
                .testTag("receiver_source_pc")
        )
    }
}

@Composable
private fun ReceiverSourceOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "receiverSourceBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "receiverSourceText"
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
private fun PcIpInputField(
    pcIp: String,
    isValidIp: Boolean,
    isReceiving: Boolean,
    onPcIpChange: (String) -> Unit,
    context: Context
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextField(
            value = pcIp,
            onValueChange = onPcIpChange,
            placeholder = {
                Text(
                    text = "IP do computador (ex: 192.168.1.10)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 15.sp
                )
            },
            enabled = !isReceiving,
            isError = pcIp.isNotEmpty() && !isValidIp,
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
                            onPcIpChange(pasted)
                            Toast.makeText(context, "IP colado", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isReceiving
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
                .testTag("pc_ip_input")
        )

        if (pcIp.isNotEmpty() && !isValidIp) {
            Text(
                text = "IP inválido",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp)
            )
        } else {
            Text(
                text = "Execute pc/Iniciar_AudioBridge_PC.bat no Windows (porta 5000)",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp)
            )
        }
    }
}

@Composable
private fun LocalIpHeader(
    localIp: String,
    context: Context
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("IP AudioBridge", localIp)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, "IP copiado", Toast.LENGTH_SHORT).show()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = "O seu IP",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = localIp,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("local_ip_text")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copiar IP",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ReceiverActionButton(
    isReceiving: Boolean,
    isEnabled: Boolean,
    statusColor: Color,
    pulseScale: Float,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(144.dp)
    ) {
        if (isReceiving) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.14f))
            )
        }

        Surface(
            onClick = { if (isReceiving) onStopClick() else onStartClick() },
            enabled = isEnabled,
            shape = CircleShape,
            color = when {
                isReceiving -> MaterialTheme.colorScheme.error
                isEnabled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier
                .size(108.dp)
                .testTag(if (isReceiving) "stop_receiver_button" else "start_receiver_button")
        ) {
            val contentColor = if (isReceiving || isEnabled) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isReceiving) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isReceiving) "Parar" else "Ouvir",
                    tint = contentColor,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isReceiving) "Parar" else "Ouvir",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun ReceiverStatusText(
    statusColor: Color,
    isActuallyReceiving: Boolean,
    isConnecting: Boolean,
    isReceiving: Boolean,
    isComputerMode: Boolean,
    isAnnouncing: Boolean,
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
                    isActuallyReceiving && isComputerMode -> "A receber do PC"
                    isActuallyReceiving -> "A receber áudio"
                    isConnecting -> "A ligar ao computador..."
                    isReceiving && isComputerMode -> "Aguardar áudio do PC"
                    isReceiving && isAnnouncing -> "Visível na rede"
                    isReceiving -> "À espera de emissor"
                    errorMessage != null -> "Erro de ligação"
                    else -> "Inactivo"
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

@Composable
private fun VolumeRow(
    volume: Float,
    onVolumeChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(
            onClick = { onVolumeChange(if (volume > 0f) 0f else 1f) },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = if (volume == 0f) Icons.Default.VolumeOff else Icons.Default.VolumeDown,
                contentDescription = "Silenciar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Slider(
            value = volume,
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
            modifier = Modifier
                .weight(1f)
                .testTag("receiver_volume_slider")
        )

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Default.VolumeUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun VisibilitySection(
    isPublicMode: Boolean,
    channelName: String,
    onPublicModeToggle: (Boolean) -> Unit,
    onChannelNameChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isPublicMode) "Canal público" else "Canal privado",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Switch(
                checked = isPublicMode,
                onCheckedChange = onPublicModeToggle,
                modifier = Modifier.testTag("public_mode_switch")
            )
        }

        AnimatedVisibility(visible = isPublicMode) {
            TextField(
                value = channelName,
                onValueChange = onChannelNameChange,
                placeholder = {
                    Text(
                        text = "Nome do canal",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 14.sp
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
