package com.bhaskar.tangle.presentation.app

import com.bhaskar.tangle.Screen
import com.bhaskar.tangle.domain.inference.InferenceBackend
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.network.PeerNodeInfo
import io.github.vinceglb.filekit.PlatformFile

sealed interface AppIntent {
    data class NavigateTopLevel(val screen: Screen) : AppIntent
    data class NavigateTo(val screen: Screen) : AppIntent
    data object NavigateBack : AppIntent

    data class ExplainItem(val itemId: ItemId) : AppIntent
    data object DismissExplainItem : AppIntent

    data object OpenModelSheet : AppIntent
    data object DismissModelSheet : AppIntent
    data class DownloadModel(val url: String, val fileName: String) : AppIntent
    data class DeleteModel(val fileName: String) : AppIntent
    data class SelectInferenceBackend(val backend: InferenceBackend) : AppIntent
    data class UpdateReasoningUrl(val url: String) : AppIntent
    data class UpdateActionUrl(val url: String) : AppIntent
    data class UpdateEmbeddingUrl(val url: String) : AppIntent
    data class ToggleCustomModelUrl(val role: String) : AppIntent

    data object OpenPeerMeshSheet : AppIntent
    data object DismissPeerMeshSheet : AppIntent
    data class TogglePeerServer(val enabled: Boolean) : AppIntent
    data class ToggleHostAi(val enabled: Boolean) : AppIntent
    data class UpdateRemoteIp(val ip: String) : AppIntent
    data object TogglePeerAdvanced : AppIntent
    data object ConnectPeer : AppIntent
    data object ScanPeers : AppIntent
    data class SelectDiscoveredPeer(val peer: PeerNodeInfo) : AppIntent
    data class ToggleUseRemoteAi(val enabled: Boolean) : AppIntent
    data class ToggleAutoSync(val enabled: Boolean) : AppIntent
    data object SyncNow : AppIntent

    data class IngestPickedFiles(val files: List<PlatformFile>) : AppIntent
    data class StageClipboardText(val text: String) : AppIntent
    data object ClearStagedClipboardText : AppIntent
    data class ShowToast(val message: String) : AppIntent
    data object DismissToast : AppIntent
}
