package com.bhaskar.tangle.presentation.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.Screen
import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.ModelDownloader
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.writeSharedItemFileBytes
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.repository.ChatRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.navigation.TopLevelBackStack
import com.bhaskar.tangle.presentation.util.CapturedClipboardFile
import com.bhaskar.tangle.presentation.util.ClipboardPasteHandler
import com.bhaskar.tangle.presentation.util.ClipboardPayload
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

class AppViewModel(
    private val spaceRepo: SpaceRepository,
    private val captureItemUseCase: CaptureItemUseCase,
    private val processItemUseCase: ProcessItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler,
    private val modelDownloader: ModelDownloader,
    private val peerController: PeerNetworkController,
    private val compositeClient: CompositeInferenceClient,
    private val clipboardPasteHandler: ClipboardPasteHandler,
    private val chatRepository: ChatRepository? = null
) : ViewModel() {

    private val navBackStack: TopLevelBackStack<Screen> = TopLevelBackStack(Screen.Inbox)

    private val _state = MutableStateFlow(
        AppState(
            modelStatus = modelDownloader.status.value,
            preferredBackend = compositeClient.preferredBackend,
            activeHardwareBackend = compositeClient.activeHardwareBackend,
            peerState = peerController.state.value,
            clusteringProgress = processItemUseCase.clusteringProgress.value,
            remoteIpDraft = peerController.state.value.remoteHostIp,
            backStack = navBackStack.backStack
        )
    )
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var toastDismissJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            chatRepository?.clearAllMessages()
        }
        viewModelScope.launch {
            launch {
                spaceRepo.observeAll().collect { spaces ->
                    _state.update { it.copy(allSpaces = spaces) }
                }
            }
            launch {
                modelDownloader.status.collect { status ->
                    _state.update { it.copy(modelStatus = status) }
                }
            }
            launch {
                peerController.state.collect { peerState ->
                    _state.update { it.copy(peerState = peerState) }
                }
            }
            launch {
                processItemUseCase.clusteringProgress.collect { progress ->
                    _state.update { it.copy(clusteringProgress = progress) }
                }
            }
            launch {
                compositeClient.telemetry.collect {
                    _state.update { state ->
                        state.copy(
                            preferredBackend = compositeClient.preferredBackend,
                            activeHardwareBackend = compositeClient.activeHardwareBackend
                        )
                    }
                }
            }
        }
    }

    fun handleIntent(intent: AppIntent) {
        when (intent) {
            is AppIntent.NavigateTopLevel -> {
                navBackStack.addTopLevel(intent.screen)
                _state.update { it.copy(backStack = navBackStack.backStack) }
            }
            is AppIntent.NavigateTo -> {
                navBackStack.add(intent.screen)
                _state.update { it.copy(backStack = navBackStack.backStack) }
            }
            AppIntent.NavigateBack -> {
                if (navBackStack.removeLast()) {
                    _state.update { it.copy(backStack = navBackStack.backStack) }
                }
            }

            is AppIntent.ExplainItem -> _state.update { it.copy(explainingItemId = intent.itemId) }
            AppIntent.DismissExplainItem -> _state.update { it.copy(explainingItemId = null) }

            AppIntent.OpenModelSheet -> {
                viewModelScope.launch(Dispatchers.IO) {
                    modelDownloader.refreshStatus()
                }
                _state.update {
                    it.copy(
                        showModelSheet = true,
                        preferredBackend = compositeClient.preferredBackend,
                        activeHardwareBackend = compositeClient.activeHardwareBackend
                    )
                }
            }
            AppIntent.DismissModelSheet -> _state.update { it.copy(showModelSheet = false) }
            is AppIntent.DownloadModel -> {
                viewModelScope.launch(Dispatchers.IO) {
                    modelDownloader.downloadModel(intent.url, intent.fileName)
                }
            }
            is AppIntent.DeleteModel -> {
                viewModelScope.launch(Dispatchers.IO) {
                    modelDownloader.deleteModel(intent.fileName)
                }
            }
            is AppIntent.SelectInferenceBackend -> {
                _state.update { it.copy(preferredBackend = intent.backend) }
                viewModelScope.launch(Dispatchers.IO) {
                    compositeClient.setPreferredBackend(intent.backend)
                    _state.update {
                        it.copy(
                            preferredBackend = compositeClient.preferredBackend,
                            activeHardwareBackend = compositeClient.activeHardwareBackend
                        )
                    }
                    showToast("Inference backend switched to ${intent.backend.title}")
                }
            }
            is AppIntent.UpdateReasoningUrl -> _state.update { it.copy(reasoningUrl = intent.url) }
            is AppIntent.UpdateActionUrl -> _state.update { it.copy(actionUrl = intent.url) }
            is AppIntent.UpdateEmbeddingUrl -> _state.update { it.copy(embeddingUrl = intent.url) }
            is AppIntent.ToggleCustomModelUrl -> {
                _state.update {
                    when (intent.role) {
                        "reasoning" -> it.copy(showCustomReasoningUrl = !it.showCustomReasoningUrl)
                        "action" -> it.copy(showCustomActionUrl = !it.showCustomActionUrl)
                        "embedding" -> it.copy(showCustomEmbeddingUrl = !it.showCustomEmbeddingUrl)
                        else -> it
                    }
                }
            }

            AppIntent.OpenPeerMeshSheet -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.refreshLocalNodeInfo()
                }
                _state.update {
                    it.copy(
                        showPeerMeshSheet = true,
                        remoteIpDraft = it.remoteIpDraft.ifEmpty { it.peerState.remoteHostIp }
                    )
                }
            }
            AppIntent.DismissPeerMeshSheet -> _state.update { it.copy(showPeerMeshSheet = false) }
            is AppIntent.TogglePeerServer -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.setServerRunning(intent.enabled)
                }
            }
            is AppIntent.ToggleHostAi -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.setHostingAiEnabled(intent.enabled)
                }
            }
            is AppIntent.UpdateRemoteIp -> {
                _state.update { it.copy(remoteIpDraft = intent.ip) }
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.updateRemoteEndpoint(intent.ip)
                    compositeClient.refreshTelemetry()
                }
            }
            AppIntent.TogglePeerAdvanced -> {
                _state.update { it.copy(showPeerAdvanced = !it.showPeerAdvanced) }
            }
            AppIntent.ConnectPeer -> {
                val targetIp = _state.value.remoteIpDraft
                viewModelScope.launch(Dispatchers.IO) {
                    if (targetIp.isNotBlank()) {
                        peerController.updateRemoteEndpoint(targetIp)
                    }
                    peerController.connectToPeer()
                    compositeClient.refreshTelemetry()
                }
            }
            AppIntent.ScanPeers -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.scanForNearbyPeers()
                }
            }
            is AppIntent.SelectDiscoveredPeer -> {
                _state.update {
                    it.copy(remoteIpDraft = "${intent.peer.ipAddress}:${intent.peer.port}")
                }
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.updateRemoteEndpoint(intent.peer.ipAddress, intent.peer.port)
                    peerController.connectToPeer()
                    compositeClient.refreshTelemetry()
                }
            }
            is AppIntent.ToggleUseRemoteAi -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.setUseRemoteAi(intent.enabled)
                    compositeClient.refreshTelemetry()
                }
            }
            is AppIntent.ToggleAutoSync -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.setAutoSyncEnabled(intent.enabled)
                }
            }
            AppIntent.SyncNow -> {
                viewModelScope.launch(Dispatchers.IO) {
                    peerController.syncWithConnectedPeer()
                }
            }

            is AppIntent.IngestPickedFiles -> ingestPickedFiles(intent.files)
            is AppIntent.StageClipboardText -> _state.update { it.copy(stagedClipboardText = intent.text) }
            AppIntent.ClearStagedClipboardText -> _state.update { it.copy(stagedClipboardText = null) }
            is AppIntent.ShowToast -> showToast(intent.message)
            AppIntent.DismissToast -> {
                toastDismissJob?.cancel()
                _state.update { it.copy(toastMessage = null) }
            }
        }
    }

    fun handleClipboardShortcutPaste(): Boolean {
        return when (val payload = clipboardPasteHandler.readClipboardSync()) {
            is ClipboardPayload.MediaOrFiles -> {
                if (payload.files.isNotEmpty()) {
                    captureClipboardMediaFiles(payload.files)
                    showToast("Captured ${payload.files.first().displayName} from clipboard")
                    true
                } else {
                    false
                }
            }
            is ClipboardPayload.Text -> {
                _state.update { it.copy(stagedClipboardText = payload.text) }
                false
            }
            ClipboardPayload.Empty -> false
        }
    }

    private fun captureClipboardMediaFiles(files: List<CapturedClipboardFile>) {
        viewModelScope.launch(Dispatchers.IO) {
            for (file in files) {
                val item = captureItemUseCase.execute(file.contentType, file.localPath)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun ingestPickedFiles(pickedFiles: List<PlatformFile>) {
        if (pickedFiles.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            for (platformFile in pickedFiles) {
                val bytes = runCatching { platformFile.readBytes() }.getOrNull() ?: continue
                val uniquePrefix = Random.nextLong(100_000L, 999_999_999L)
                val safeName = "${uniquePrefix}_${platformFile.name.ifBlank { "file.txt" }}"
                val savedPath = writeSharedItemFileBytes(safeName, bytes) ?: continue
                val ext = platformFile.extension.lowercase()
                val contentType = when (ext) {
                    "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
                    "pdf" -> ContentType.PDF
                    "docx", "xlsx" -> ContentType.DOCX
                    else -> ContentType.TEXT
                }
                val item = captureItemUseCase.execute(contentType, savedPath)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun showToast(message: String) {
        toastDismissJob?.cancel()
        _state.update { it.copy(toastMessage = message) }
        toastDismissJob = viewModelScope.launch {
            delay(3500.milliseconds)
            _state.update { it.copy(toastMessage = null) }
        }
    }
}
