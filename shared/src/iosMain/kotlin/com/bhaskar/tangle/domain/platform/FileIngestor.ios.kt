package com.bhaskar.tangle.domain.platform

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.UniformTypeIdentifiers.UTTypeText
import platform.darwin.NSObject

interface FileIngestor {
    val isSupported: Boolean
    fun pickFile()
}

@OptIn(ExperimentalForeignApi::class)
class IosFileIngestor(
    private val captureItemUseCase: CaptureItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) : FileIngestor {

    override val isSupported: Boolean = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Strong reference to active delegate so Kotlin/Native GC does not collect it before dismissal
    private var activeDelegate: UIDocumentPickerDelegateProtocol? = null

    override fun pickFile() {
        val rootViewController = findRootViewController() ?: return
        val contentTypes = listOfNotNull(
            UTTypeImage,
            UTTypePDF,
            UTTypePlainText,
            UTTypeText,
            UTTypeData,
            UTTypeItem
        )
        val picker = UIDocumentPickerViewController(
            forOpeningContentTypes = contentTypes,
            asCopy = false
        )
        picker.allowsMultipleSelection = false

        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>
            ) {
                try {
                    didPickDocumentsAtURLs.filterIsInstance<NSURL>().forEach { pickedUrl ->
                        ingestPickedUrl(pickedUrl)
                    }
                } finally {
                    activeDelegate = null
                }
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                activeDelegate = null
            }
        }

        activeDelegate = delegate
        picker.delegate = delegate
        rootViewController.presentViewController(picker, animated = true, completion = null)
    }

    private fun ingestPickedUrl(url: NSURL) {
        val accessed = url.startAccessingSecurityScopedResource()
        val destPath = try {
            val sharedDir = ensureSharedItemsDir()
            val rawName = url.lastPathComponent
                ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: "file.txt"
            val targetPath = "$sharedDir/${NSUUID().UUIDString}_$rawName"
            val fileManager = NSFileManager.defaultManager
            if (fileManager.fileExistsAtPath(targetPath)) {
                fileManager.removeItemAtPath(targetPath, error = null)
            }
            val copied = fileManager.copyItemAtURL(
                srcURL = url,
                toURL = NSURL.fileURLWithPath(targetPath),
                error = null
            )
            if (copied) targetPath else null
        } finally {
            if (accessed) {
                url.stopAccessingSecurityScopedResource()
            }
        } ?: return

        val contentType = inferContentType(destPath)
        scope.launch {
            val item = captureItemUseCase.execute(contentType, destPath)
            itemProcessingScheduler.scheduleItemProcessing(item.id)
        }
    }

    private fun inferContentType(path: String): ContentType {
        val ext = path.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
            "pdf" -> ContentType.PDF
            "docx", "xlsx" -> ContentType.DOCX
            "txt", "md", "yaml", "yml", "json", "csv", "tsv", "xml", "log" -> ContentType.TEXT
            else -> ContentType.TEXT
        }
    }

    private fun ensureSharedItemsDir(): String {
        val paths = NSSearchPathForDirectoriesInDomains(
            directory = NSApplicationSupportDirectory,
            domainMask = NSUserDomainMask,
            expandTilde = true
        )
        val baseDir = (paths.firstOrNull() as? String) ?: ""
        val sharedItemsDir = "$baseDir/shared_items"
        val fileManager = NSFileManager.defaultManager
        if (!fileManager.fileExistsAtPath(sharedItemsDir)) {
            fileManager.createDirectoryAtPath(
                path = sharedItemsDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }
        return sharedItemsDir
    }

    private fun findRootViewController(): UIViewController? {
        val app = UIApplication.sharedApplication
        val sceneRoot = app.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
            .firstOrNull { it.isKeyWindow() }
            ?.rootViewController
            ?: app.keyWindow?.rootViewController
        var top = sceneRoot
        while (top?.presentedViewController != null) {
            top = top.presentedViewController
        }
        return top
    }
}
