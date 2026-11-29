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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                    Text(
                        text = stringResource(R.string.app_name),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Seletor de abas leve e limpo (apenas texto)
            Row(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(3.dp)
                    .testTag("mode_tab_row")
            ) {
                ModeTabItem(
                    label = stringResource(R.string.sender_mode),
                    selected = selectedMode == AppMode.SENDER,
                    onClick = { viewModel.selectMode(AppMode.SENDER) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sender_tab")
                )
                ModeTabItem(
                    label = stringResource(R.string.receiver_mode),
                    selected = selectedMode == AppMode.RECEIVER,
                    onClick = { viewModel.selectMode(AppMode.RECEIVER) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("receiver_tab")
                )
                ModeTabItem(
                    label = "Canais",
                    selected = selectedMode == AppMode.CHANNELS,
                    onClick = { viewModel.selectMode(AppMode.CHANNELS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("channels_tab")
                )
            }

            Crossfade(
                targetState = selectedMode,
                label = "modeCrossfade",
                modifier = Modifier.fillMaxSize()
            ) { mode ->
                when (mode) {
                    AppMode.SENDER -> {
                        SenderScreen(
                            targetIp = targetIp,
                            isTransmitting = isTransmitting,
                            errorMessage = senderError,
                            audioSourceType = audioSourceType,
                            onIpChange = viewModel::setTargetIp,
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
                            onRefresh = viewModel::startChannelDiscovery
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "tabBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tabText"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 13.sp,
            color = textColor
        )
    }
}
