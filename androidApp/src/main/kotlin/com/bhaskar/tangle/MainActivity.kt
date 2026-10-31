package com.bhaskar.tangle

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.bhaskar.tangle.data.platform.ShareIntentHandler
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val shareIntentHandler: ShareIntentHandler by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        
        if (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_SEND_MULTIPLE) {
            shareIntentHandler.handleIntent(intent)
        }

        setContent {
            val filePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val mime = contentResolver.getType(uri) ?: "text/plain"
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                    }
                    shareIntentHandler.handleIntent(sendIntent)
                }
            }
            App(onPickFile = { filePicker.launch(arrayOf("*/*")) })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            shareIntentHandler.handleIntent(intent)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}