package com.bhaskar.tangle.presentation.app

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
    val stagedClipboardText: String? = null
)
