package com.bhaskar.tangle.presentation.app

import com.bhaskar.tangle.Screen

import com.bhaskar.tangle.domain.inference.InferenceBackend
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.network.PeerNetworkState
import com.bhaskar.tangle.domain.usecase.ClusteringProgress

data class AppState(
    val allSpaces: List<Space> = emptyList(),
    val modelStatus: ModelStatus = ModelStatus(),
    val preferredBackend: InferenceBackend = InferenceBackend.GPU,
    val activeHardwareBackend: InferenceBackend? = null,
    val peerState: PeerNetworkState,
    val clusteringProgress: ClusteringProgress = ClusteringProgress(),
    val explainingItemId: ItemId? = null,
    val showModelSheet: Boolean = false,
    val showPeerMeshSheet: Boolean = false,
    val toastMessage: String? = null,
    val stagedClipboardText: String? = null,
    val reasoningUrl: String = ModelStatus.DEFAULT_LLM_URL,
    val actionUrl: String = ModelStatus.DEFAULT_ACTION_URL,
    val embeddingUrl: String = ModelStatus.DEFAULT_EMBEDDING_URL,
    val showCustomReasoningUrl: Boolean = false,
    val showCustomActionUrl: Boolean = false,
    val showCustomEmbeddingUrl: Boolean = false,
    val showPeerAdvanced: Boolean = false,
    val remoteIpDraft: String = "",
    val backStack: List<Screen> = listOf(Screen.Inbox)
) {
    val currentScreen: Screen
        get() = backStack.lastOrNull() ?: Screen.Inbox

    val canGoBack: Boolean
        get() = backStack.size > 1
}
