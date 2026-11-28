package com.bhaskar.tangle

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_NAME
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.navigation.NavDisplay
import com.bhaskar.tangle.navigation.NavDisplayTransitions
import com.bhaskar.tangle.navigation.NavEntry
import com.bhaskar.tangle.navigation.PlatformBackHandler
import com.bhaskar.tangle.navigation.TopLevelBackStack
import com.bhaskar.tangle.navigation.entryProvider
import com.bhaskar.tangle.navigation.metadata
import com.bhaskar.tangle.presentation.app.AppIntent
import com.bhaskar.tangle.presentation.app.AppState
import com.bhaskar.tangle.presentation.app.AppViewModel
import com.bhaskar.tangle.presentation.chat.ChatIntent
import com.bhaskar.tangle.presentation.chat.ChatScreen
import com.bhaskar.tangle.presentation.chat.ChatViewModel
import com.bhaskar.tangle.presentation.clusterexplain.ClusterExplainSheet
import com.bhaskar.tangle.presentation.clusterexplain.ClusterExplainViewModel
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.TangleDestination
import com.bhaskar.tangle.presentation.components.TangleDock
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.components.TangleToast
import com.bhaskar.tangle.presentation.inbox.InboxScreen
import com.bhaskar.tangle.presentation.inbox.InboxViewModel
import com.bhaskar.tangle.presentation.models.ModelSettingsSheet
import com.bhaskar.tangle.presentation.models.PeerMeshSheet
import com.bhaskar.tangle.presentation.search.SearchScreen
import com.bhaskar.tangle.presentation.search.SearchViewModel
import com.bhaskar.tangle.presentation.spaces.SpaceDetailScreen
import com.bhaskar.tangle.presentation.spaces.SpaceDetailViewModel
import com.bhaskar.tangle.presentation.spaces.SpacesIntent
import com.bhaskar.tangle.presentation.spaces.SpacesScreen
import com.bhaskar.tangle.presentation.spaces.SpacesViewModel
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import tangle.shared.generated.resources.Res
import tangle.shared.generated.resources.btn_back
import tangle.shared.generated.resources.on_device

sealed interface Screen {
    data object Inbox : Screen
    data object Spaces : Screen
    data object Search : Screen
    data class SpaceDetail(val spaceId: SpaceId) : Screen
    data class Chat(val spaceId: SpaceId, val initialQuery: String? = null) : Screen
}

@Composable
fun App(onPickFile: (() -> Unit)? = null) {
    TangleTheme {
        val navBackStack = remember { TopLevelBackStack<Screen>(Screen.Inbox) }
        val appViewModel = koinViewModel<AppViewModel>()
        val inboxViewModel = koinViewModel<InboxViewModel>()
        val spacesViewModel = koinViewModel<SpacesViewModel>()
        val searchViewModel = koinViewModel<SearchViewModel>()
        val globalChatViewModel = koinViewModel<ChatViewModel>(
            key = GLOBAL_SPACE_ID
        ) { parametersOf(SpaceId(GLOBAL_SPACE_ID)) }
        val appState by appViewModel.state.collectAsState()

        val fileKitPickerLauncher = rememberFilePickerLauncher(
            type = FileKitType.File(),
            mode = FileKitMode.Multiple()
        ) { pickedFiles: List<PlatformFile>? ->
            if (!pickedFiles.isNullOrEmpty()) {
                appViewModel.handleIntent(AppIntent.IngestPickedFiles(pickedFiles))
            }
        }
        val effectiveOnPickFile: () -> Unit = onPickFile ?: { fileKitPickerLauncher.launch() }

        val currentKey = navBackStack.currentKey
        val isTopLevel = currentKey is Screen.Inbox ||
            currentKey is Screen.Spaces ||
            currentKey is Screen.Search

        Scaffold(
            containerColor = TangleTheme.colors.background,
            contentWindowInsets = WindowInsets.navigationBars
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .consumeWindowInsets(paddingValues)
                    .handlePasteShortcut { appViewModel.handleClipboardShortcutPaste() }
            ) {
                AppNavHost(
                    navBackStack = navBackStack,
                    appViewModel = appViewModel,
                    inboxViewModel = inboxViewModel,
                    spacesViewModel = spacesViewModel,
                    searchViewModel = searchViewModel,
                    globalChatViewModel = globalChatViewModel,
                    appState = appState,
                    effectiveOnPickFile = effectiveOnPickFile
                )

                if (isTopLevel) {
                    val destination = when (val key = navBackStack.currentKey) {
                        Screen.Inbox -> TangleDestination.INBOX
                        Screen.Spaces -> TangleDestination.SPACES
                        Screen.Search -> TangleDestination.SEARCH
                        is Screen.Chat -> if (key.spaceId.value == GLOBAL_SPACE_ID) TangleDestination.ASK_AI else TangleDestination.INBOX
                        else -> TangleDestination.INBOX
                    }
                    TangleDock(
                        currentDestination = destination,
                        onNavigate = { dest ->
                            when (dest) {
                                TangleDestination.INBOX -> navBackStack.addTopLevel(Screen.Inbox)
                                TangleDestination.SPACES -> navBackStack.addTopLevel(Screen.Spaces)
                                TangleDestination.SEARCH -> navBackStack.addTopLevel(Screen.Search)
                                TangleDestination.ASK_AI -> navBackStack.add(Screen.Chat(SpaceId(GLOBAL_SPACE_ID)))
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                TangleToast(
                    message = appState.toastMessage ?: "",
                    visible = appState.toastMessage != null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 116.dp)
                )
            }
        }

        AppGlobalOverlays(
            appViewModel = appViewModel,
            appState = appState
        )
    }
}

private fun bottomTabIndex(screen: Screen): Int? = when (screen) {
    Screen.Inbox -> 0
    Screen.Search -> 1
    Screen.Spaces -> 2
    else -> null
}

private fun horizontalTabTransition(forwardRight: Boolean): ContentTransform {
    val spec = tween<IntOffset>(260, easing = FastOutSlowInEasing)
    val fadeSpec = tween<Float>(220, easing = FastOutSlowInEasing)
    return if (forwardRight) {
        (slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = spec) + fadeIn(fadeSpec)) togetherWith
            (slideOutHorizontally(targetOffsetX = { -it / 2 }, animationSpec = spec) + fadeOut(fadeSpec))
    } else {
        (slideInHorizontally(initialOffsetX = { -it / 2 }, animationSpec = spec) + fadeIn(fadeSpec)) togetherWith
            (slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = spec) + fadeOut(fadeSpec))
    }
}

private fun verticalPopupTransitionSpec(): AnimatedContentTransitionScope<NavEntry<Screen>>.() -> ContentTransform = {
    ContentTransform(
        targetContentEnter = slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + fadeIn(tween(220)),
        initialContentExit = scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(240, easing = FastOutSlowInEasing)
        ) + fadeOut(targetAlpha = 0.85f, animationSpec = tween(200)),
        targetContentZIndex = 1f
    )
}

private fun verticalPopdownTransitionSpec(): AnimatedContentTransitionScope<NavEntry<Screen>>.() -> ContentTransform = {
    ContentTransform(
        targetContentEnter = scaleIn(
            initialScale = 0.96f,
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ) + fadeIn(initialAlpha = 0.85f, animationSpec = tween(220)),
        initialContentExit = slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(200)),
        targetContentZIndex = -1f
    )
}

@Composable
private fun AppNavHost(
    navBackStack: TopLevelBackStack<Screen>,
    appViewModel: AppViewModel,
    inboxViewModel: InboxViewModel,
    spacesViewModel: SpacesViewModel,
    searchViewModel: SearchViewModel,
    globalChatViewModel: ChatViewModel,
    appState: AppState,
    effectiveOnPickFile: () -> Unit
) {
    val verticalSheetMetadata = remember {
        metadata {
            put(NavDisplayTransitions.TransitionKey, verticalPopupTransitionSpec())
            put(NavDisplayTransitions.PopTransitionKey, verticalPopdownTransitionSpec())
        }
    }

    NavDisplay(
        backStack = navBackStack.backStack,
        onBack = { navBackStack.removeLast() },
        transitionSpec = {
            val initialIdx = bottomTabIndex(initialState.key)
            val targetIdx = bottomTabIndex(targetState.key)
            if (initialIdx != null && targetIdx != null && initialIdx != targetIdx) {
                horizontalTabTransition(forwardRight = targetIdx > initialIdx)
            } else {
                horizontalTabTransition(forwardRight = true)
            }
        },
        popTransitionSpec = {
            val initialIdx = bottomTabIndex(initialState.key)
            val targetIdx = bottomTabIndex(targetState.key)
            if (initialIdx != null && targetIdx != null && initialIdx != targetIdx) {
                horizontalTabTransition(forwardRight = targetIdx > initialIdx)
            } else {
                horizontalTabTransition(forwardRight = false)
            }
        },
        entryProvider = entryProvider {
            entry<Screen.Inbox> {
                val state by inboxViewModel.state.collectAsState()
                InboxScreen(
                    state = state,
                    onIntent = inboxViewModel::handleIntent,
                    onItemLongPress = { appViewModel.handleIntent(AppIntent.ExplainItem(it)) },
                    onOpenSpace = { spaceId -> navBackStack.add(Screen.SpaceDetail(spaceId)) },
                    onPickFile = effectiveOnPickFile,
                    stagedDraftText = appState.stagedClipboardText,
                    onClearStagedDraft = { appViewModel.handleIntent(AppIntent.ClearStagedClipboardText) },
                    modelStatus = appState.modelStatus,
                    clusteringProgress = appState.clusteringProgress,
                    onOpenModelDownload = { appViewModel.handleIntent(AppIntent.OpenModelSheet) },
                    onOpenPeerMesh = { appViewModel.handleIntent(AppIntent.OpenPeerMeshSheet) },
                    onAskAI = { query ->
                        navBackStack.add(Screen.Chat(SpaceId(GLOBAL_SPACE_ID), initialQuery = query))
                    },
                    modifier = Modifier.fillMaxSize().statusBarsPadding()
                )
            }
            entry<Screen.Spaces> {
                val state by spacesViewModel.state.collectAsState()
                SpacesScreen(
                    state = state,
                    onIntent = { intent ->
                        if (intent is SpacesIntent.OpenSpace) {
                            navBackStack.add(Screen.SpaceDetail(intent.id))
                        } else {
                            spacesViewModel.handleIntent(intent)
                        }
                    },
                    onOpenModelDownload = { appViewModel.handleIntent(AppIntent.OpenModelSheet) },
                    onOpenPeerMesh = { appViewModel.handleIntent(AppIntent.OpenPeerMeshSheet) },
                    modifier = Modifier.fillMaxSize().statusBarsPadding()
                )
            }
            entry<Screen.Search> {
                val state by searchViewModel.state.collectAsState()
                SearchScreen(
                    state = state,
                    onIntent = searchViewModel::handleIntent,
                    effects = searchViewModel.effects,
                    onItemClick = { item ->
                        if (item.spaceId != null) {
                            navBackStack.add(Screen.SpaceDetail(item.spaceId))
                        } else {
                            appViewModel.handleIntent(AppIntent.ExplainItem(item.id))
                        }
                    },
                    onSpaceClick = { spaceId ->
                        navBackStack.add(Screen.SpaceDetail(spaceId))
                    },
                    onOpenSettings = { appViewModel.handleIntent(AppIntent.OpenModelSheet) },
                    onOpenPeerMesh = { appViewModel.handleIntent(AppIntent.OpenPeerMeshSheet) },
                    onAskQuery = { query ->
                        navBackStack.add(Screen.Chat(SpaceId(GLOBAL_SPACE_ID), initialQuery = query))
                    },
                    onShowToast = { msg -> appViewModel.handleIntent(AppIntent.ShowToast(msg)) },
                    stagedDraftText = appState.stagedClipboardText,
                    onClearStagedDraft = { appViewModel.handleIntent(AppIntent.ClearStagedClipboardText) },
                    modifier = Modifier.fillMaxSize().statusBarsPadding()
                )
            }
            entry<Screen.SpaceDetail>(metadata = verticalSheetMetadata) { screen ->
                val viewModel = koinViewModel<SpaceDetailViewModel>(
                    key = screen.spaceId.value
                ) { parametersOf(screen.spaceId) }
                val state by viewModel.state.collectAsState()

                SpaceDetailScreen(
                    state = state,
                    onBack = { navBackStack.removeLast() },
                    onChat = { navBackStack.add(Screen.Chat(screen.spaceId)) },
                    onItemLongPress = { appViewModel.handleIntent(AppIntent.ExplainItem(it)) },
                    onItemUncluster = viewModel::unclusterItem,
                    onItemDelete = viewModel::deleteItem,
                    onIntent = viewModel::handleIntent,
                    modifier = Modifier.fillMaxSize()
                )
            }
            entry<Screen.Chat>(metadata = verticalSheetMetadata) { screen ->
                val isGlobal = screen.spaceId.value == GLOBAL_SPACE_ID
                val viewModel = if (isGlobal) {
                    globalChatViewModel
                } else {
                    koinViewModel<ChatViewModel>(
                        key = screen.spaceId.value
                    ) { parametersOf(screen.spaceId) }
                }
                val state by viewModel.state.collectAsState()
                val space = appState.allSpaces.firstOrNull { it.id == screen.spaceId }
                val displayName = if (isGlobal) GLOBAL_SPACE_NAME else (space?.name ?: "Space")
                val pigment = if (isGlobal) SpacePigment.LILAC else (space?.let { SpacePigment.forSpace(it) } ?: SpacePigment.TANGERINE)

                LaunchedEffect(screen.initialQuery) {
                    if (!screen.initialQuery.isNullOrBlank()) {
                        viewModel.sendInitialPromptIfPresent(screen.initialQuery)
                    }
                }

                Scaffold(
                    topBar = {
                        val onDeviceText = stringResource(Res.string.on_device)
                        TopAppBar(
                            title = {
                                Text(
                                    text = formatChatHeader(displayName, onDeviceText),
                                    style = TangleTheme.typography.title
                                )
                            },
                            navigationIcon = {
                                if (!isGlobal || navBackStack.canGoBack) {
                                    CircleIconButton(
                                        icon = TangleIcons.ArrowLeft,
                                        contentDescription = stringResource(Res.string.btn_back),
                                        onClick = { navBackStack.removeLast() },
                                        modifier = Modifier
                                            .padding(horizontal = TangleTheme.dimens.spacing.lg)
                                    )
                                }
                            },
                            actions = {
                                if (state.messages.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .padding(end = TangleTheme.dimens.spacing.lg)
                                            .clip(CircleShape)
                                            .background(TangleTheme.colors.surfaceSunken)
                                            .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                                            .clickable { viewModel.handleIntent(ChatIntent.ClearChat) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Clear Chat",
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink2
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = TangleTheme.colors.surface,
                                titleContentColor = TangleTheme.colors.textPrimary
                            )
                        )
                    },
                    containerColor = TangleTheme.colors.background
                ) { chatPadding ->
                    ChatScreen(
                        state = state,
                        onIntent = viewModel::handleIntent,
                        spaceName = displayName,
                        pigment = pigment,
                        onItemClick = { item ->
                            appViewModel.handleIntent(AppIntent.ExplainItem(item.id))
                        },
                        onSpaceClick = { spaceId ->
                            navBackStack.add(Screen.SpaceDetail(spaceId))
                        },
                        modifier = Modifier
                            .padding(chatPadding)
                            .consumeWindowInsets(chatPadding)
                    )
                }
            }
        }
    )
}

@Composable
private fun AppGlobalOverlays(
    appViewModel: AppViewModel,
    appState: AppState
) {
    val explainingItemId = appState.explainingItemId
    if (explainingItemId != null) {
        PlatformBackHandler(enabled = true) {
            appViewModel.handleIntent(AppIntent.DismissExplainItem)
        }
        val explainViewModel = koinViewModel<ClusterExplainViewModel>(
            key = explainingItemId.value
        ) {
            parametersOf(explainingItemId)
        }
        val explainState by explainViewModel.state.collectAsState()
        ClusterExplainSheet(
            state = explainState,
            onDismiss = { appViewModel.handleIntent(AppIntent.DismissExplainItem) }
        )
    }

    if (appState.showModelSheet) {
        PlatformBackHandler(enabled = true) {
            appViewModel.handleIntent(AppIntent.DismissModelSheet)
        }
        ModelSettingsSheet(
            status = appState.modelStatus,
            onDownloadReasoning = { url ->
                appViewModel.handleIntent(AppIntent.DownloadModel(url, ModelStatus.DEFAULT_LLM_FILE))
            },
            onDeleteReasoning = {
                appViewModel.handleIntent(AppIntent.DeleteModel(ModelStatus.DEFAULT_LLM_FILE))
            },
            onDownloadAction = { url ->
                appViewModel.handleIntent(AppIntent.DownloadModel(url, ModelStatus.DEFAULT_ACTION_FILE))
            },
            onDeleteAction = {
                appViewModel.handleIntent(AppIntent.DeleteModel(ModelStatus.DEFAULT_ACTION_FILE))
            },
            onDownloadEmbedding = { url ->
                appViewModel.handleIntent(AppIntent.DownloadModel(url, ModelStatus.DEFAULT_EMBEDDING_FILE))
            },
            onDeleteEmbedding = {
                appViewModel.handleIntent(AppIntent.DeleteModel(ModelStatus.DEFAULT_EMBEDDING_FILE))
            },
            onDismiss = { appViewModel.handleIntent(AppIntent.DismissModelSheet) },
            preferredBackend = appState.preferredBackend,
            activeHardwareBackend = appState.activeHardwareBackend,
            onSelectBackend = { backend ->
                appViewModel.handleIntent(AppIntent.SelectInferenceBackend(backend))
            }
        )
    }

    if (appState.showPeerMeshSheet) {
        PlatformBackHandler(enabled = true) {
            appViewModel.handleIntent(AppIntent.DismissPeerMeshSheet)
        }
        PeerMeshSheet(
            peerState = appState.peerState,
            onTogglePeerServer = { enabled ->
                appViewModel.handleIntent(AppIntent.TogglePeerServer(enabled))
            },
            onToggleHostAi = { enabled ->
                appViewModel.handleIntent(AppIntent.ToggleHostAi(enabled))
            },
            onUpdateRemoteIp = { ip ->
                appViewModel.handleIntent(AppIntent.UpdateRemoteIp(ip))
            },
            onConnectPeer = {
                appViewModel.handleIntent(AppIntent.ConnectPeer)
            },
            onScanPeers = {
                appViewModel.handleIntent(AppIntent.ScanPeers)
            },
            onSelectDiscoveredPeer = { peer ->
                appViewModel.handleIntent(AppIntent.SelectDiscoveredPeer(peer))
            },
            onToggleUseRemoteAi = { enabled ->
                appViewModel.handleIntent(AppIntent.ToggleUseRemoteAi(enabled))
            },
            onToggleAutoSync = { enabled ->
                appViewModel.handleIntent(AppIntent.ToggleAutoSync(enabled))
            },
            onSyncNow = {
                appViewModel.handleIntent(AppIntent.SyncNow)
            },
            onDismiss = { appViewModel.handleIntent(AppIntent.DismissPeerMeshSheet) }
        )
    }
}

private fun Modifier.handlePasteShortcut(onPaste: () -> Boolean): Modifier =
    onPreviewKeyEvent { event ->
        if ((event.isMetaPressed || event.isCtrlPressed) && event.key == Key.V && event.type == KeyEventType.KeyDown) {
            onPaste()
        } else {
            false
        }
    }

private fun formatChatHeader(displayName: String, onDeviceText: String): String =
    "$displayName · $onDeviceText"
