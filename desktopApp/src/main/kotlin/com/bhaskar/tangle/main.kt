package com.bhaskar.tangle

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.bhaskar.tangle.data.platform.DesktopFileIngestion
import com.bhaskar.tangle.di.appModule
import com.bhaskar.tangle.di.platformModule
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.java.KoinJavaComponent.getKoin
import java.awt.Component
import java.awt.Container
import java.awt.Taskbar
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.event.ContainerAdapter
import java.awt.event.ContainerEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun main() = application {
    FileKit.init(appId = "Tangle")
    startKoin {
        modules(appModule, platformModule())
    }

    val awtIcon = remember { loadAppIcon() }
    LaunchedEffect(awtIcon) {
        if (awtIcon != null) {
            runCatching {
                if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE)) {
                    Taskbar.getTaskbar().iconImage = awtIcon
                }
            }
        }
    }

    val windowIcon = remember(awtIcon) { awtIcon?.let { BitmapPainter(it.toComposeImageBitmap()) } }
    val ingestion = getKoin().get<DesktopFileIngestion>()

    Window(
        onCloseRequest = ::exitApplication,
        title = "Tangle",
        icon = windowIcon,
    ) {
        val coroutineScope = rememberCoroutineScope()

        LaunchedEffect(window) {
            installDropTarget(window) { droppedFile ->
                coroutineScope.launch {
                    ingestion.ingestPlatformFile(PlatformFile(droppedFile))
                }
            }
        }

        App()
    }
}

private fun installDropTarget(component: Component, onFileDropped: (File) -> Unit) {
    component.dropTarget = object : DropTarget() {
        override fun dragEnter(evt: DropTargetDragEvent) = evt.acceptDrag(DnDConstants.ACTION_COPY)
        override fun dragOver(evt: DropTargetDragEvent) = evt.acceptDrag(DnDConstants.ACTION_COPY)
        override fun drop(evt: DropTargetDropEvent) {
            runCatching {
                evt.acceptDrop(DnDConstants.ACTION_COPY)
                val files = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>
                files?.filterIsInstance<File>()?.forEach(onFileDropped)
                evt.dropComplete(true)
            }.onFailure { evt.dropComplete(false) }
        }
    }
    if (component is Container) {
        component.addContainerListener(object : ContainerAdapter() {
            override fun componentAdded(e: ContainerEvent) {
                e.child?.let { installDropTarget(it, onFileDropped) }
            }
        })
        component.components.forEach { installDropTarget(it, onFileDropped) }
    }
}

private fun loadAppIcon(): BufferedImage? = runCatching {
    Thread.currentThread().contextClassLoader
        ?.getResourceAsStream("icons/tangle.png")
        ?.use { ImageIO.read(it) }
}.getOrNull()
