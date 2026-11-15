package com.bhaskar.tangle.presentation.util

import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.UriHandler
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Handles user execution of procedural [SpaceAction] tickets across screens.
 * Normalizes destination URLs, constructs calendar event templates, and copies payloads to clipboard.
 */
object ShortcutActionHandler {

    /**
     * Ensures web targets have an explicit protocol scheme to prevent invalid intent resolution.
     */
    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    /**
     * Formats a web intent URL to open Google Calendar with a pre-filled event template.
     */
    fun buildGoogleCalendarTemplateUrl(title: String): String {
        val encoded = title.replace(" ", "%20")
        return "https://calendar.google.com/calendar/render?action=TEMPLATE&text=$encoded"
    }

    /**
     * Executes the appropriate system action (clipboard copy, browser navigation, or calendar deep-link)
     * corresponding to the given [SpaceAction].
     */
    fun execute(
        action: SpaceAction,
        clipboard: Clipboard,
        uriHandler: UriHandler,
        coroutineScope: CoroutineScope
    ) {
        when (action.actionType) {
            SpaceActionType.COPY_VALUE,
            SpaceActionType.SUM_EXPENSES,
            SpaceActionType.SUMMARY_NOTE -> {
                coroutineScope.launch {
                    clipboard.setClipEntry(createClipEntry(action.payload))
                }
            }
            SpaceActionType.OPEN_LINK -> {
                val targetUrl = normalizeUrl(action.payload)
                runCatching { uriHandler.openUri(targetUrl) }
            }
            SpaceActionType.REMINDER -> {
                coroutineScope.launch {
                    clipboard.setClipEntry(createClipEntry(action.payload))
                }
                val calendarUrl = buildGoogleCalendarTemplateUrl(action.payload)
                runCatching { uriHandler.openUri(calendarUrl) }
            }
        }
    }
}
