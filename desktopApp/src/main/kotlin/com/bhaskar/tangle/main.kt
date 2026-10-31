package com.bhaskar.tangle

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.bhaskar.tangle.data.platform.DesktopFileIngestion
import com.bhaskar.tangle.di.appModule
import com.bhaskar.tangle.di.platformModule
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.java.KoinJavaComponent.getKoin
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File

fun main() = application {
    startKoin {
        modules(appModule, platformModule())
    }
    
    val ingestion = getKoin().get<DesktopFileIngestion>()

    Window(
        onCloseRequest = ::exitApplication,
        title = "Tangle",
    ) {
        val coroutineScope = rememberCoroutineScope()

        LaunchedEffect(window) {
            window.dropTarget = object : DropTarget() {
                override fun drop(evt: DropTargetDropEvent) {
                    try {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        val droppedFiles = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>
                        droppedFiles?.filterIsInstance<File>()?.forEach { file ->
                            coroutineScope.launch {
                                ingestion.ingestFile(file)
                            }
                        }
                        evt.dropComplete(true)
                    } catch (e: Exception) {
                        evt.dropComplete(false)
                    }
                }
            }
        }

        App(
            onPickFile = {
                coroutineScope.launch {
                    ingestion.pickAndIngestFile()
                }
            }
        )
    }
}
