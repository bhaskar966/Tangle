package com.bhaskar.tangle

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceTelemetryState
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelDownloader
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.PeerNetworkState
import com.bhaskar.tangle.domain.usecase.ClusteringProgress
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import kotlinx.coroutines.launch
import com.bhaskar.tangle.navigation.NavDisplay
import com.bhaskar.tangle.navigation.PlatformBackHandler
import com.bhaskar.tangle.navigation.TopLevelBackStack
import com.bhaskar.tangle.navigation.entryProvider
import com.bhaskar.tangle.presentation.chat.ChatScreen
import com.bhaskar.tangle.presentation.chat.ChatViewModel
import com.bhaskar.tangle.presentation.clusterexplain.ClusterExplainSheet
import com.bhaskar.tangle.presentation.clusterexplain.ClusterExplainViewModel
import com.bhaskar.tangle.presentation.inbox.InboxScreen
import com.bhaskar.tangle.presentation.inbox.InboxViewModel
import com.bhaskar.tangle.presentation.models.ModelSettingsDialog
import com.bhaskar.tangle.presentation.spaces.SpaceDetailScreen
import com.bhaskar.tangle.presentation.spaces.SpaceDetailViewModel
import com.bhaskar.tangle.presentation.spaces.SpacesIntent
import com.bhaskar.tangle.presentation.spaces.SpacesScreen
import com.bhaskar.tangle.presentation.spaces.SpacesViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

sealed interface Screen {
    data object Inbox : Screen
    data object Spaces : Screen
    data class SpaceDetail(val spaceId: SpaceId) : Screen
    data class Chat(val spaceId: SpaceId) : Screen
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(onPickFile: (() -> Unit)? = null) {
    MaterialTheme {
        val navBackStack = remember { TopLevelBackStack<Screen>(Screen.Inbox) }
        var explainingItemId by remember { mutableStateOf<ItemId?>(null) }
        var showModelDialog by remember { mutableStateOf(false) }

        val modelDownloader = koinInject<ModelDownloader>()
        val modelStatus by modelDownloader.status.collectAsState()
        val peerController = koinInject<PeerNetworkController>()
        val peerState by peerController.state.collectAsState()
        val compositeClient = koinInject<CompositeInferenceClient>()
        val telemetry by compositeClient.telemetry.collectAsState()
        val coroutineScope = rememberCoroutineScope()
        val processItemUseCase = koinInject<ProcessItemUseCase>()
        val clusteringProgress by processItemUseCase.clusteringProgress.collectAsState()

        val currentKey = navBackStack.currentKey
        val isTopLevel = currentKey is Screen.Inbox || currentKey is Screen.Spaces

        Scaffold(
            topBar = {
                if (isTopLevel) {
                    AiTelemetryStatusBar(
                        telemetry = telemetry,
                        peerState = peerState,
                        onOpenSettings = {
                            modelDownloader.refreshStatus()
                            coroutineScope.launch { peerController.refreshLocalNodeInfo() }
                            showModelDialog = true
                        },
                        onEvictModel = {
                            coroutineScope.launch {
                                compositeClient.evictActiveModel()
                            }
                        }
                    )
                }
            },
            bottomBar = {
                Column {
                    if (clusteringProgress.isClustering) {
                        ClusteringStatusBar(progress = clusteringProgress)
                    }
                    if (isTopLevel) {
                        NavigationBar {
                            NavigationBarItem(
                                selected = navBackStack.topLevelKey == Screen.Inbox,
                                onClick = { navBackStack.addTopLevel(Screen.Inbox) },
                                icon = { Text("🏠") },
                                label = { Text("Inbox") }
                            )
                            NavigationBarItem(
                                selected = navBackStack.topLevelKey == Screen.Spaces,
                                onClick = { navBackStack.addTopLevel(Screen.Spaces) },
                                icon = { Text("🗂️") },
                                label = { Text("Spaces") }
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            val rootModifier = Modifier.padding(paddingValues)

            NavDisplay(
                backStack = navBackStack.backStack,
                onBack = { navBackStack.removeLast() },
                entryProvider = entryProvider {
                    entry<Screen.Inbox> {
                        val viewModel = koinViewModel<InboxViewModel>()
                        val state by viewModel.state.collectAsState()
                        InboxScreen(
                            state = state,
                            onIntent = viewModel::handleIntent,
                            onItemLongPress = { explainingItemId = it },
                            onOpenSpace = { spaceId -> navBackStack.add(Screen.SpaceDetail(spaceId)) },
                            onPickFile = onPickFile,
                            modelStatus = modelStatus,
                            clusteringProgress = clusteringProgress,
                            onOpenModelDownload = {
                                modelDownloader.refreshStatus()
                                showModelDialog = true
                            },
                            modifier = rootModifier
                        )
                    }
                    entry<Screen.Spaces> {
                        val viewModel = koinViewModel<SpacesViewModel>()
                        val state by viewModel.state.collectAsState()
                        SpacesScreen(
                            state = state,
                            onIntent = { intent ->
                                if (intent is SpacesIntent.OpenSpace) {
                                    navBackStack.add(Screen.SpaceDetail(intent.id))
                                } else {
                                    viewModel.handleIntent(intent)
                                }
                            },
                            modifier = rootModifier
                        )
                    }
                    entry<Screen.SpaceDetail> { screen ->
                        val viewModel = koinViewModel<SpaceDetailViewModel>(
                            key = screen.spaceId.value
                        ) { parametersOf(screen.spaceId) }
                        val state by viewModel.state.collectAsState()

                        SpaceDetailScreen(
                            state = state,
                            onBack = { navBackStack.removeLast() },
                            onChat = { navBackStack.add(Screen.Chat(screen.spaceId)) },
                            onItemLongPress = { explainingItemId = it },
                            onItemUncluster = viewModel::unclusterItem,
                            onItemDelete = viewModel::deleteItem,
                            onIntent = viewModel::handleIntent
                        )
                    }
                    entry<Screen.Chat> { screen ->
                        val viewModel = koinViewModel<ChatViewModel>(
                            key = screen.spaceId.value
                        ) { parametersOf(screen.spaceId) }
                        val state by viewModel.state.collectAsState()

                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    title = { Text("Chat with Space") },
                                    navigationIcon = {
                                        IconButton(onClick = { navBackStack.removeLast() }) {
                                            Text("←")
                                        }
                                    },
                                    actions = {
                                        TextButton(onClick = {
                                            modelDownloader.refreshStatus()
                                            showModelDialog = true
                                        }) {
                                            Text(
                                                when (modelStatus.llmState) {
                                                    ModelDownloadState.DOWNLOADED -> "AI Ready"
                                                    ModelDownloadState.DOWNLOADING -> "DL ${modelStatus.llmProgressPct}%"
                                                    else -> "Download AI Model"
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        ) { chatPadding ->
                            ChatScreen(
                                state = state,
                                onIntent = viewModel::handleIntent,
                                modifier = Modifier.padding(chatPadding)
                            )
                        }
                    }
                }
            )
        }

        if (explainingItemId != null) {
            PlatformBackHandler(enabled = true) {
                explainingItemId = null
            }
            val explainViewModel = koinViewModel<ClusterExplainViewModel>(
                key = explainingItemId!!.value
            ) {
                parametersOf(explainingItemId)
            }
            val explainState by explainViewModel.state.collectAsState()
            ClusterExplainSheet(
                state = explainState,
                onDismiss = { explainingItemId = null }
            )
        }

        if (showModelDialog) {
            PlatformBackHandler(enabled = true) {
                showModelDialog = false
            }
            ModelSettingsDialog(
                status = modelStatus,
                onDownloadReasoning = { url ->
                    modelDownloader.downloadModel(url, ModelStatus.DEFAULT_LLM_FILE)
                },
                onDeleteReasoning = {
                    modelDownloader.deleteModel(ModelStatus.DEFAULT_LLM_FILE)
                },
                onDownloadAction = { url ->
                    modelDownloader.downloadModel(url, ModelStatus.DEFAULT_ACTION_FILE)
                },
                onDeleteAction = {
                    modelDownloader.deleteModel(ModelStatus.DEFAULT_ACTION_FILE)
                },
                onDownloadEmbedding = { url ->
                    modelDownloader.downloadModel(url, ModelStatus.DEFAULT_EMBEDDING_FILE)
                },
                onDeleteEmbedding = {
                    modelDownloader.deleteModel(ModelStatus.DEFAULT_EMBEDDING_FILE)
                },
                peerState = peerState,
                onTogglePeerServer = { enabled ->
                    peerController.setServerRunning(enabled)
                },
                onToggleHostAi = { enabled ->
                    peerController.setHostingAiEnabled(enabled)
                },
                onUpdateRemoteIp = { ip ->
                    peerController.updateRemoteEndpoint(ip)
                    compositeClient.refreshTelemetry()
                },
                onConnectPeer = {
                    coroutineScope.launch {
                        peerController.connectToPeer()
                        compositeClient.refreshTelemetry()
                    }
                },
                onScanPeers = {
                    coroutineScope.launch {
                        peerController.scanForNearbyPeers()
                    }
                },
                onSelectDiscoveredPeer = { peer ->
                    coroutineScope.launch {
                        peerController.updateRemoteEndpoint(peer.ipAddress, peer.port)
                        peerController.connectToPeer()
                        compositeClient.refreshTelemetry()
                    }
                },
                onToggleUseRemoteAi = { enabled ->
                    peerController.setUseRemoteAi(enabled)
                    compositeClient.refreshTelemetry()
                },
                onToggleAutoSync = { enabled ->
                    peerController.setAutoSyncEnabled(enabled)
                },
                onSyncNow = {
                    coroutineScope.launch {
                        peerController.syncWithConnectedPeer()
                    }
                },
                onDismiss = { showModelDialog = false }
            )
        }
    }
}

@Composable
fun AiTelemetryStatusBar(
    telemetry: InferenceTelemetryState,
    peerState: PeerNetworkState,
    onOpenSettings: () -> Unit,
    onEvictModel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val roleBadge = telemetry.residentRole?.name ?: "IDLE"
                val meshBadge = when {
                    peerState.connectedPeer != null -> "Mesh: ${peerState.connectedPeer.deviceName}"
                    peerState.serverRunning -> "Host:${peerState.localNode.port}"
                    else -> null
                }
                val summaryLine = listOfNotNull(
                    "🧠 ${telemetry.activeBackend}",
                    "RAM: $roleBadge",
                    meshBadge,
                    telemetry.lastTaskSummary
                ).joinToString(" • ")
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (telemetry.residentRole != null) {
                    TextButton(
                        onClick = onEvictModel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Evict RAM", style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Models & Mesh", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun ClusteringStatusBar(progress: ClusteringProgress) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val total = progress.totalInBatch
            val currentStep = (progress.completedInBatch + 1).coerceAtMost(total.coerceAtLeast(1))
            if (total > 1) {
                LinearProgressIndicator(
                    progress = { progress.completedInBatch.toFloat() / total.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = if (total > 1) {
                        "Clustering items into Spaces… ($currentStep/$total)"
                    } else {
                        "Clustering item into Space…"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
