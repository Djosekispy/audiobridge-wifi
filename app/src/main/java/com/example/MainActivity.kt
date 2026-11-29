package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.AudioSourceType
import com.example.ui.components.ChannelsScreen
import com.example.ui.components.ReceiverScreen
import com.example.ui.components.SenderScreen
import com.example.ui.theme.AudioBridgeTheme
import com.example.viewmodel.AppMode
import com.example.viewmodel.AudioBridgeViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: AudioBridgeViewModel by viewModels()

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startSender(result.resultCode, result.data)
        } else {
            Toast.makeText(
                this,
                "Permissão de captura de ecrã recusada.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordAudioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
        if (recordAudioGranted) {
            if (viewModel.audioSourceType.value == AudioSourceType.MICROPHONE) {
                viewModel.startSender(-1, null)
            } else {
                requestMediaProjection()
            }
        } else {
            Toast.makeText(
                this,
                "Permissão de gravação de áudio é necessária.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AudioBridgeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AudioBridgeApp(
                        viewModel = viewModel,
                        onRequestStartSender = { checkPermissionsAndStartSender() },
                        onRequestStopSender = { viewModel.stopSender() },
                        onRequestStartReceiver = { viewModel.startReceiver() },
                        onRequestStopReceiver = { viewModel.stopReceiver() }
                    )
                }
            }
        }
    }

    private fun checkPermissionsAndStartSender() {
        val permissionsToRequest = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            if (viewModel.audioSourceType.value == AudioSourceType.MICROPHONE) {
                viewModel.startSender(-1, null)
            } else {
                requestMediaProjection()
            }
        }
    }

    private fun requestMediaProjection() {
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = projectionManager.createScreenCaptureIntent()
        projectionLauncher.launch(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioBridgeApp(
    viewModel: AudioBridgeViewModel,
    onRequestStartSender: () -> Unit,
    onRequestStopSender: () -> Unit,
    onRequestStartReceiver: () -> Unit,
    onRequestStopReceiver: () -> Unit
) {
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val targetIp by viewModel.targetIp.collectAsStateWithLifecycle()
    val pcIp by viewModel.pcIp.collectAsStateWithLifecycle()
    val receiverSourceType by viewModel.receiverSourceType.collectAsStateWithLifecycle()
    val localIp by viewModel.localIp.collectAsStateWithLifecycle()
    val receiverVolume by viewModel.receiverVolume.collectAsStateWithLifecycle()

    val isPublicMode by viewModel.isPublicMode.collectAsStateWithLifecycle()
    val channelName by viewModel.channelName.collectAsStateWithLifecycle()
    val discoveredChannels by viewModel.discoveredChannels.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val isAnnouncing by viewModel.isAnnouncing.collectAsStateWithLifecycle()
    val audioSourceType by viewModel.audioSourceType.collectAsStateWithLifecycle()

    val isTransmitting by viewModel.isTransmitting.collectAsStateWithLifecycle()
    val senderError by viewModel.senderError.collectAsStateWithLifecycle()

    val isReceiving by viewModel.isReceiving.collectAsStateWithLifecycle()
    val isReceiverConnecting by viewModel.isReceiverConnecting.collectAsStateWithLifecycle()
    val receiverPackets by viewModel.receiverPacketsCount.collectAsStateWithLifecycle()
    val receiverError by viewModel.receiverError.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            BottomNavigationButtonsBar(
                selectedMode = selectedMode,
                onSelectMode = viewModel::selectMode
            )
        }
    ) { innerPadding ->
        Crossfade(
            targetState = selectedMode,
            label = "modeCrossfade",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { mode ->
            when (mode) {
                AppMode.SENDER -> {
                    SenderScreen(
                        targetIp = targetIp,
                        isTransmitting = isTransmitting,
                        errorMessage = senderError,
                        audioSourceType = audioSourceType,
                        onIpChange = viewModel::setTargetIp,
                        onBroadcastClick = viewModel::setBroadcastTarget,
                        onAudioSourceChange = viewModel::setAudioSourceType,
                        onStartClick = onRequestStartSender,
                        onStopClick = onRequestStopSender
                    )
                }
                AppMode.RECEIVER -> {
                    ReceiverScreen(
                        localIp = localIp,
                        receiverSourceType = receiverSourceType,
                        pcIp = pcIp,
                        isReceiving = isReceiving,
                        isConnecting = isReceiverConnecting,
                        volume = receiverVolume,
                        packetsCount = receiverPackets,
                        errorMessage = receiverError,
                        isPublicMode = isPublicMode,
                        channelName = channelName,
                        isAnnouncing = isAnnouncing,
                        onReceiverSourceChange = viewModel::setReceiverSourceType,
                        onPcIpChange = viewModel::setPcIp,
                        onVolumeChange = viewModel::setReceiverVolume,
                        onPublicModeToggle = viewModel::setPublicMode,
                        onChannelNameChange = viewModel::setChannelName,
                        onStartClick = onRequestStartReceiver,
                        onStopClick = onRequestStopReceiver
                    )
                }
                AppMode.CHANNELS -> {
                    ChannelsScreen(
                        discoveredChannels = discoveredChannels,
                        isDiscovering = isDiscovering,
                        selectedIp = targetIp,
                        selectedPcIp = pcIp,
                        onSelectChannel = viewModel::selectDiscoveredChannel,
                        onAddTargetChannel = viewModel::addTargetIp,
                        onRefresh = viewModel::startChannelDiscovery
                    )
                }
            }
        }
    }
}

/**
 * Barra de navegação principal inferior com botões-tab tácteis,
 * respeitando a área segura de gestos/botões do sistema.
 */
@Composable
private fun BottomNavigationButtonsBar(
    selectedMode: AppMode,
    onSelectMode: (AppMode) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 500.dp)
                        .fillMaxWidth()
                        .testTag("mode_tab_row"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomButtonTab(
                        label = stringResource(R.string.sender_mode),
                        selectedIcon = Icons.Rounded.Podcasts,
                        unselectedIcon = Icons.Outlined.Podcasts,
                        selected = selectedMode == AppMode.SENDER,
                        onClick = { onSelectMode(AppMode.SENDER) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sender_tab")
                    )
                    BottomButtonTab(
                        label = stringResource(R.string.receiver_mode),
                        selectedIcon = Icons.Rounded.Headphones,
                        unselectedIcon = Icons.Outlined.Headphones,
                        selected = selectedMode == AppMode.RECEIVER,
                        onClick = { onSelectMode(AppMode.RECEIVER) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receiver_tab")
                    )
                    BottomButtonTab(
                        label = "Canais",
                        selectedIcon = Icons.Rounded.WifiTethering,
                        unselectedIcon = Icons.Outlined.WifiTethering,
                        selected = selectedMode == AppMode.CHANNELS,
                        onClick = { onSelectMode(AppMode.CHANNELS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("channels_tab")
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomButtonTab(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        label = "bottomTabContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "bottomTabContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        } else {
            Color.Transparent
        },
        label = "bottomTabBorder"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor
            )
        }
    }
}
