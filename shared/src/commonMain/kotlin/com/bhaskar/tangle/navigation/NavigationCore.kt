package com.bhaskar.tangle.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlin.reflect.KClass

/**
 * Navigation 3 style entry, metadata, and entryProvider DSL (`recipes/basic.md`, `recipes/animations.md`).
 */
class NavEntry<T : Any>(
    val key: T,
    val contentKey: Any = key.toString(),
    val metadata: Map<String, Any> = emptyMap(),
    val content: @Composable (T) -> Unit
)

object NavDisplayTransitions {
    const val TransitionKey = "nav3_transition_spec"
    const val PopTransitionKey = "nav3_pop_transition_spec"
}

fun metadata(builder: MutableMap<String, Any>.() -> Unit): Map<String, Any> =
    buildMap(builder)

class EntryProviderBuilder<T : Any> {
    private data class EntryRegistration<T : Any>(
        val metadata: Map<String, Any>,
        val content: @Composable (T) -> Unit
    )

    private val registrations = mutableMapOf<KClass<out T>, EntryRegistration<T>>()

    inline fun <reified K : T> entry(
        metadata: Map<String, Any> = emptyMap(),
        noinline content: @Composable (K) -> Unit
    ) {
        registerEntry(K::class, metadata) { key -> content(key as K) }
    }

    @PublishedApi
    internal fun registerEntry(
        clazz: KClass<out T>,
        metadata: Map<String, Any>,
        content: @Composable (T) -> Unit
    ) {
        registrations[clazz] = EntryRegistration(metadata = metadata, content = content)
    }

    fun build(): (T) -> NavEntry<T> = { key ->
        val registration = registrations[key::class]
            ?: error("Unknown navigation key: $key")
        NavEntry(
            key = key,
            contentKey = key.toString(),
            metadata = registration.metadata,
            content = registration.content
        )
    }
}

inline fun <T : Any> entryProvider(
    builder: EntryProviderBuilder<T>.() -> Unit
): (T) -> NavEntry<T> = EntryProviderBuilder<T>().apply(builder).build()

/**
 * Navigation 3 TopLevelBackStack (`recipes/common-ui.md`) maintaining separate stacks per
 * top-level destination while flattening into a single observable `backStack` for `NavDisplay`.
 */
class TopLevelBackStack<T : Any>(private val startKey: T) {

    private var topLevelStacks: LinkedHashMap<T, MutableList<T>> = linkedMapOf(
        startKey to mutableListOf(startKey)
    )

    var topLevelKey: T = startKey
        private set

    var backStack: List<T> = listOf(startKey)
        private set

    val currentKey: T
        get() = backStack.lastOrNull() ?: startKey

    val canGoBack: Boolean
        get() = backStack.size > 1

    private fun updateBackStack() {
        backStack = topLevelStacks.values.flatten()
    }

    fun addTopLevel(key: T) {
        if (topLevelStacks[key] == null) {
            topLevelStacks[key] = mutableListOf(key)
        } else {
            topLevelStacks.apply {
                remove(key)?.let { put(key, it) }
            }
        }
        topLevelKey = key
        updateBackStack()
    }

    fun add(key: T) {
        topLevelStacks[topLevelKey]?.add(key)
        updateBackStack()
    }

    fun removeLast(): Boolean {
        if (backStack.size <= 1) return false
        val removedKey = topLevelStacks[topLevelKey]?.removeLastOrNull()
        if (removedKey != null) {
            topLevelStacks.remove(removedKey)
        }
        topLevelKey = topLevelStacks.keys.lastOrNull() ?: startKey
        updateBackStack()
        return true
    }
}

/**
 * Navigation 3 NavDisplay (`recipes/basic.md`, `recipes/animations.md`): renders the top key from
 * `backStack` with `rememberSaveableStateHolder`, per-entry `metadata` transition overrides,
 * cleanup of popped entry states, and system Back handling.
 */
@Composable
fun <T : Any> NavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    transitionSpec: AnimatedContentTransitionScope<NavEntry<T>>.() -> ContentTransform = {
        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
    },
    popTransitionSpec: AnimatedContentTransitionScope<NavEntry<T>>.() -> ContentTransform = {
        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
    },
    entryProvider: (T) -> NavEntry<T>
) {
    val activeKey = backStack.lastOrNull() ?: return
    val saveableStateHolder = rememberSaveableStateHolder()
    var previousBackStackSize by remember { mutableIntStateOf(backStack.size) }
    val isPop = backStack.size < previousBackStackSize
    SideEffect { previousBackStackSize = backStack.size }

    val seenContentKeys = remember { mutableSetOf<Any>() }
    val currentContentKeys = backStack.map { it.toString() }.toSet()
    LaunchedEffect(currentContentKeys) {
        val removedKeys = seenContentKeys - currentContentKeys
        seenContentKeys.clear()
        seenContentKeys.addAll(currentContentKeys)
        if (removedKeys.isNotEmpty()) {
            delay(300L)
            val activeKeysAfterDelay = backStack.map { it.toString() }.toSet()
            removedKeys.forEach { key ->
                if (key !in activeKeysAfterDelay) {
                    saveableStateHolder.removeState(key)
                }
            }
        }
    }

    PlatformBackHandler(enabled = backStack.size > 1, onBack = onBack)

    val activeEntry = remember(activeKey) { entryProvider(activeKey) }
    AnimatedContent(
        targetState = activeEntry,
        modifier = modifier,
        contentKey = { it.contentKey },
        label = "NavDisplayTransition",
        transitionSpec = {
            @Suppress("UNCHECKED_CAST")
            val overrideSpec = if (isPop) {
                initialState.metadata[NavDisplayTransitions.PopTransitionKey]
                    as? (AnimatedContentTransitionScope<NavEntry<T>>.() -> ContentTransform)
            } else {
                targetState.metadata[NavDisplayTransitions.TransitionKey]
                    as? (AnimatedContentTransitionScope<NavEntry<T>>.() -> ContentTransform)
            }
            overrideSpec?.invoke(this) ?: if (isPop) popTransitionSpec() else transitionSpec()
        }
    ) { entry ->
        saveableStateHolder.SaveableStateProvider(entry.contentKey) {
            entry.content(entry.key)
        }
    }
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
