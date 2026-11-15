package com.bhaskar.tangle.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * Navigation 3 style entry and entryProvider DSL (`recipes/basic.md`).
 */
class NavEntry<T : Any>(
    val key: T,
    val content: @Composable (T) -> Unit
)

class EntryProviderBuilder<T : Any> {
    @PublishedApi
    internal val builders = mutableMapOf< kotlin.reflect.KClass<out T>, @Composable (T) -> Unit>()

    inline fun <reified K : T> entry(noinline content: @Composable (K) -> Unit) {
        builders[K::class] = { key -> content(key as K) }
    }

    fun build(): (T) -> NavEntry<T> = { key ->
        val renderer = builders[key::class]
            ?: error("Unknown navigation key: $key")
        NavEntry(key, renderer)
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

    private var topLevelStacks: LinkedHashMap<T, SnapshotStateList<T>> = linkedMapOf(
        startKey to mutableStateListOf(startKey)
    )

    var topLevelKey by mutableStateOf(startKey)
        private set

    val backStack = mutableStateListOf(startKey)

    val currentKey: T
        get() = backStack.lastOrNull() ?: startKey

    val canGoBack: Boolean
        get() = backStack.size > 1

    private fun updateBackStack() {
        backStack.clear()
        backStack.addAll(topLevelStacks.flatMap { it.value })
    }

    fun addTopLevel(key: T) {
        if (topLevelStacks[key] == null) {
            topLevelStacks[key] = mutableStateListOf(key)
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
 * Navigation 3 NavDisplay (`recipes/basic.md`): renders the top key from `backStack`
 * and intercepts system Back whenever `backStack.size > 1`.
 */
@Composable
fun <T : Any> NavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    entryProvider: (T) -> NavEntry<T>
) {
    val activeKey = backStack.lastOrNull() ?: return
    val saveableStateHolder = rememberSaveableStateHolder()
    PlatformBackHandler(enabled = backStack.size > 1, onBack = onBack)
    saveableStateHolder.SaveableStateProvider(activeKey.toString()) {
        key(activeKey) {
            val entry = entryProvider(activeKey)
            entry.content(activeKey)
        }
    }
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
