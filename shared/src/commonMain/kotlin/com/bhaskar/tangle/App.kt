package com.bhaskar.tangle

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelDownloader
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.ClusteringProgress
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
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
        val processItemUseCase = koinInject<ProcessItemUseCase>()
        val clusteringProgress by processItemUseCase.clusteringProgress.collectAsState()

        val currentKey = navBackStack.currentKey
        val isTopLevel = currentKey is Screen.Inbox || currentKey is Screen.Spaces

        Scaffold(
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
                            onItemDelete = viewModel::deleteItem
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
            ModelDownloadDialog(
                status = modelStatus,
                onDownloadLlm = { url ->
                    modelDownloader.downloadModel(url, ModelStatus.DEFAULT_LLM_FILE)
                },
                onDeleteLlm = {
                    modelDownloader.deleteModel(ModelStatus.DEFAULT_LLM_FILE)
                },
                onDownloadEmbedding = { url ->
                    modelDownloader.downloadModel(url, ModelStatus.DEFAULT_EMBEDDING_FILE)
                },
                onDeleteEmbedding = {
                    modelDownloader.deleteModel(ModelStatus.DEFAULT_EMBEDDING_FILE)
                },
                onDismiss = { showModelDialog = false }
            )
        }
    }
}

@Composable
fun ModelDownloadDialog(
    status: ModelStatus,
    onDownloadLlm: (String) -> Unit,
    onDeleteLlm: () -> Unit,
    onDownloadEmbedding: (String) -> Unit,
    onDeleteEmbedding: () -> Unit,
    onDismiss: () -> Unit
) {
    var llmUrl by remember { mutableStateOf(ModelStatus.DEFAULT_LLM_URL) }
    var embUrl by remember { mutableStateOf(ModelStatus.DEFAULT_EMBEDDING_URL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("On-Device AI Models") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Models are downloaded on demand only when you click Download below (never auto-downloaded or bundled).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (status.modelsDirectory.isNotBlank()) {
                    Text(
                        "Path: ${status.modelsDirectory}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                HorizontalDivider()

                // LLM Model Section
                Text("1. Generation / Agent Model (${ModelStatus.DEFAULT_LLM_FILE})", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Status: ${status.llmState.name}" +
                        if (status.llmState == ModelDownloadState.DOWNLOADING) " (${status.llmProgressPct}%)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = when (status.llmState) {
                        ModelDownloadState.DOWNLOADED -> MaterialTheme.colorScheme.primary
                        ModelDownloadState.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (status.llmState == ModelDownloadState.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { status.llmProgressPct / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = llmUrl,
                    onValueChange = { llmUrl = it },
                    label = { Text("LLM Model URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (status.llmState == ModelDownloadState.DOWNLOADED) {
                        OutlinedButton(
                            onClick = onDeleteLlm,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Delete Model")
                        }
                    }
                    Button(
                        onClick = { onDownloadLlm(llmUrl.trim()) },
                        enabled = status.llmState != ModelDownloadState.DOWNLOADING && llmUrl.isNotBlank()
                    ) {
                        Text(
                            when (status.llmState) {
                                ModelDownloadState.DOWNLOADED -> "Re-Download LLM"
                                ModelDownloadState.DOWNLOADING -> "Downloading..."
                                else -> "Download LLM Model"
                            }
                        )
                    }
                }

                HorizontalDivider()

                // Embedding Model Section
                Text("2. Optional Embedding Model (${ModelStatus.DEFAULT_EMBEDDING_FILE})", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Status: ${status.embeddingState.name}" +
                        if (status.embeddingState == ModelDownloadState.DOWNLOADING) " (${status.embeddingProgressPct}%)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = when (status.embeddingState) {
                        ModelDownloadState.DOWNLOADED -> MaterialTheme.colorScheme.primary
                        ModelDownloadState.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (status.embeddingState == ModelDownloadState.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { status.embeddingProgressPct / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = embUrl,
                    onValueChange = { embUrl = it },
                    label = { Text("Embedding Model URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (status.embeddingState == ModelDownloadState.DOWNLOADED) {
                        OutlinedButton(
                            onClick = onDeleteEmbedding,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Delete Model")
                        }
                    }
                    OutlinedButton(
                        onClick = { onDownloadEmbedding(embUrl.trim()) },
                        enabled = status.embeddingState != ModelDownloadState.DOWNLOADING && embUrl.isNotBlank()
                    ) {
                        Text(
                            when (status.embeddingState) {
                                ModelDownloadState.DOWNLOADED -> "Re-Download Embedding"
                                ModelDownloadState.DOWNLOADING -> "Downloading..."
                                else -> "Download Embedding Model"
                            }
                        )
                    }
                }

                status.errorMessage?.let { err ->
                    Text(
                        text = "Error: $err",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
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
