package com.bhaskar.tangle

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.bhaskar.tangle.data.platform.ShareIntentHandler
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val shareIntentHandler: ShareIntentHandler by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        FileKit.init(this)

        if (savedInstanceState == null) {
            handleShareIntentIfNeeded(intent)
        }

        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntentIfNeeded(intent)
    }

    private fun handleShareIntentIfNeeded(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        if ((incomingIntent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return

        val action = incomingIntent.action
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE) {
            shareIntentHandler.handleIntent(incomingIntent)
            setIntent(Intent(Intent.ACTION_MAIN))
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}