package com.bhaskar.tangle.navigation

import com.bhaskar.tangle.Screen
import com.bhaskar.tangle.domain.model.SpaceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TopLevelBackStackTest {

    @Test
    fun navigatesBackThroughHierarchyWithoutClosingEarly() {
        val stack = TopLevelBackStack<Screen>(Screen.Inbox)
        assertEquals(Screen.Inbox, stack.currentKey)
        assertFalse(stack.canGoBack)

        stack.addTopLevel(Screen.Spaces)
        assertEquals(Screen.Spaces, stack.currentKey)
        assertTrue(stack.canGoBack)

        val spaceId = SpaceId("space-1")
        stack.add(Screen.SpaceDetail(spaceId))
        assertEquals(Screen.SpaceDetail(spaceId), stack.currentKey)

        stack.add(Screen.Chat(spaceId))
        assertEquals(Screen.Chat(spaceId), stack.currentKey)

        // Back from Chat -> SpaceDetail
        assertTrue(stack.removeLast())
        assertEquals(Screen.SpaceDetail(spaceId), stack.currentKey)

        // Back from SpaceDetail -> Spaces tab
        assertTrue(stack.removeLast())
        assertEquals(Screen.Spaces, stack.currentKey)

        // Back from Spaces tab -> Inbox tab
        assertTrue(stack.removeLast())
        assertEquals(Screen.Inbox, stack.currentKey)
        assertFalse(stack.canGoBack)
    }

    @Test
    fun navigatesThroughSearchRootSeamlessly() {
        val stack = TopLevelBackStack<Screen>(Screen.Search)
        assertEquals(Screen.Search, stack.currentKey)
        assertFalse(stack.canGoBack)

        stack.addTopLevel(Screen.Inbox)
        assertEquals(Screen.Inbox, stack.currentKey)
        assertTrue(stack.canGoBack)

        stack.addTopLevel(Screen.Spaces)
        assertEquals(Screen.Spaces, stack.currentKey)

        assertTrue(stack.removeLast())
        assertEquals(Screen.Inbox, stack.currentKey)

        assertTrue(stack.removeLast())
        assertEquals(Screen.Search, stack.currentKey)
        assertFalse(stack.canGoBack)
    }

    @Test
    fun entryProviderPropagatesTransitionMetadata() {
        val customMeta = metadata {
            put(NavDisplayTransitions.TransitionKey, "popup")
            put(NavDisplayTransitions.PopTransitionKey, "popdown")
        }
        val provider = entryProvider<Screen> {
            entry<Screen.Inbox> {}
            entry<Screen.SpaceDetail>(metadata = customMeta) {}
        }

        val inboxEntry = provider(Screen.Inbox)
        val detailEntry = provider(Screen.SpaceDetail(SpaceId("s1")))

        assertTrue(inboxEntry.metadata.isEmpty())
        assertEquals("popup", detailEntry.metadata[NavDisplayTransitions.TransitionKey])
        assertEquals("popdown", detailEntry.metadata[NavDisplayTransitions.PopTransitionKey])
    }
}
