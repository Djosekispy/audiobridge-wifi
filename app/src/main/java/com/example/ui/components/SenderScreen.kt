package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.service.AudioSourceType
import com.example.utils.NetworkUtils
import com.example.utils.ParsedQrTarget
import com.example.viewmodel.RecentConnection

@Composable
fun SenderScreen(
    targetIp: String,
    isTransmitting: Boolean,
    isMuted: Boolean = false,
    errorMessage: String?,
    audioSourceType: AudioSourceType,
    recentConnections: List<RecentConnection> = emptyList(),
    onIpChange: (String) -> Unit,
    onBroadcastClick: () -> Unit,
    onQrScanned: (ParsedQrTarget) -> Unit = {},
    onSelectRecent: (RecentConnection) -> Unit = {},
    onRemoveRecent: (RecentConnection) -> Unit = {},
    onAudioSourceChange: (AudioSourceType) -> Unit,
    onToggleMute: () -> Unit = {},
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isValidIp = NetworkUtils.isValidIpList(targetIp)
    var showQrScanner by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showQrScanner = true
        } else {
            Toast.makeText(
                context,
                "Permissão de câmara necessária para ler o QR Code.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val onOpenQrScanner = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showQrScanner = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrDetected = { parsed ->
                showQrScanner = false
                onQrScanned(parsed)
                Toast.makeText(context, "IP lido: ${parsed.ip}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showQrScanner = false }
        )
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            isTransmitting && isMuted -> Color(0xFFF59E0B)
            isTransmitting -> Color(0xFF10B981)
            errorMessage != null -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outline
        },
        label = "senderStatusColor"
    )

    val statusText = when {
        isTransmitting && isMuted -> "Emissão silenciada"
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
                            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                keyboardType = KeyboardType.Ascii
                            )

                            SenderQuickActionsRow(
                                enabled = !isTransmitting,
                                onScanQrClick = onOpenQrScanner,
                                onBroadcastClick = {
                                    onBroadcastClick()
                                    Toast.makeText(context, "Modo Broadcast (todos na rede)", Toast.LENGTH_SHORT).show()
                                }
                            )

                            RecentConnectionsRow(
                                connections = recentConnections,
                                selectedIp = targetIp,
                                enabled = !isTransmitting,
                                onSelect = { item ->
                                    onSelectRecent(item)
                                    onStartClick()
                                },
                                onRemove = onRemoveRecent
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
                            if (isTransmitting) {
                                SenderMutePill(
                                    isMuted = isMuted,
                                    isMic = audioSourceType == AudioSourceType.MICROPHONE,
                                    onClick = onToggleMute
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IpAddressField(
                                ip = targetIp,
                                placeholder = "IP(s) do receptor (ex: 192.168.1.15)",
                                isValidIp = isValidIp,
                                enabled = !isTransmitting,
                                testTag = "target_ip_input",
                                context = context,
                                onIpChange = onIpChange,
                                keyboardType = KeyboardType.Ascii
                            )

                            SenderQuickActionsRow(
                                enabled = !isTransmitting,
                                onScanQrClick = onOpenQrScanner,
                                onBroadcastClick = {
                                    onBroadcastClick()
                                    Toast.makeText(context, "Modo Broadcast (todos na rede)", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        RecentConnectionsRow(
                            connections = recentConnections,
                            selectedIp = targetIp,
                            enabled = !isTransmitting,
                            onSelect = { item ->
                                onSelectRecent(item)
                                onStartClick()
                            },
                            onRemove = onRemoveRecent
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

                        if (isTransmitting) {
                            SenderMutePill(
                                isMuted = isMuted,
                                isMic = audioSourceType == AudioSourceType.MICROPHONE,
                                onClick = onToggleMute
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SenderQuickActionsRow(
    enabled: Boolean,
    onScanQrClick: () -> Unit,
    onBroadcastClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickActionPill(
            label = "Ler QR",
            icon = Icons.Rounded.QrCodeScanner,
            enabled = enabled,
            onClick = onScanQrClick,
            modifier = Modifier
                .weight(1f)
                .testTag("scan_qr_button")
        )
        QuickActionPill(
            label = "Broadcast",
            icon = Icons.Rounded.CellTower,
            enabled = enabled,
            onClick = onBroadcastClick,
            modifier = Modifier
                .weight(1f)
                .testTag("broadcast_ip_button")
        )
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        tonalElevation = 1.dp,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SenderMutePill(
    isMuted: Boolean,
    isMic: Boolean,
    onClick: () -> Unit
) {
    val icon = when {
        isMuted && isMic -> Icons.Rounded.MicOff
        isMuted -> Icons.Rounded.VolumeOff
        isMic -> Icons.Rounded.Mic
        else -> Icons.Rounded.VolumeUp
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isMuted) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isMuted) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("sender_mute_button")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (isMuted) "Retomar áudio" else "Silenciar emissão",
                tint = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isMuted) "Retomar emissão" else "Silenciar emissão",
                style = MaterialTheme.typography.labelLarge,
                color = if (isMuted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
