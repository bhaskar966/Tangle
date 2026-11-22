package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.TangleApplication
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class AndroidVectorEmbeddingClient : VectorEmbeddingClient {
    private var engine: EmbeddingEngine? = null
    private var activeModelPath: String? = null
    private val mutex = Mutex()
    private val options = EmbeddingOptions(normalize = true)

    private fun resolveEmbeddingModelFile(): File? {
        val dir = TangleApplication.appContext?.filesDir ?: return null
        val validNames = dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
            ?.map { it.name }
            .orEmpty()
        val fileName = ModelStatus.findEmbeddingFileName(validNames) ?: return null
        return File(dir, fileName)
    }

    private fun getOrInitEngineUnlocked(modelFile: File): EmbeddingEngine {
        val current = engine
        if (current != null && activeModelPath == modelFile.absolutePath) {
            return current
        }
        closeUnlocked()
        val baseDir = modelFile.parentFile ?: modelFile
        val cacheDir = File(baseDir, ".litert_cache").apply { mkdirs() }.absolutePath
        return EmbeddingEngine(
            EmbeddingEngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = cacheDir
            )
        ).also {
            it.initialize()
            engine = it
            activeModelPath = modelFile.absolutePath
        }
    }

    private fun closeUnlocked() {
        engine?.let { runCatching { it.close() } }
        engine = null
        activeModelPath = null
    }

    override suspend fun getEmbedding(text: String): FloatArray = withContext(Dispatchers.IO) {
        val formatted = formatForEmbeddingGemma2(text, EmbeddingTask.DOCUMENT)
        computeFormattedEmbedding(formatted)
    }

    override suspend fun getEmbedding(text: String, task: EmbeddingTask): FloatArray = withContext(Dispatchers.IO) {
        val formatted = formatForEmbeddingGemma2(text, task)
        computeFormattedEmbedding(formatted)
    }

    override suspend fun getEmbeddingsBatch(
        texts: List<String>,
        task: EmbeddingTask
    ): List<FloatArray> = withContext(Dispatchers.IO) {
        if (texts.isEmpty()) return@withContext emptyList()
        val formattedList = texts.map { formatForEmbeddingGemma2(it, task) }
        mutex.withLock {
            val modelFile = resolveEmbeddingModelFile()
            if (modelFile == null) {
                closeUnlocked()
                return@withLock formattedList.map { computeFallbackEmbedding(it) }
            }
            try {
                val activeEngine = getOrInitEngineUnlocked(modelFile)
                val batchInputs = formattedList.map { listOf(InputData.Text(it)) }
                val responses = activeEngine.computeEmbeddingBatch(batchInputs, options)
                responses.mapIndexed { idx, resp ->
                    val emb = resp.embedding
                    if (emb.isNotEmpty()) normalizeVectorL2(emb) else computeFallbackEmbedding(formattedList[idx])
                }
            } catch (_: Throwable) {
                closeUnlocked()
                formattedList.map { computeFallbackEmbedding(it) }
            }
        }
    }

    private suspend fun computeFormattedEmbedding(formatted: String): FloatArray {
        if (formatted.isBlank()) return computeFallbackEmbedding(formatted)
        return mutex.withLock {
            val modelFile = resolveEmbeddingModelFile()
            if (modelFile == null) {
                closeUnlocked()
                return@withLock computeFallbackEmbedding(formatted)
            }
            try {
                val activeEngine = getOrInitEngineUnlocked(modelFile)
                val emb = activeEngine.computeEmbedding(listOf(InputData.Text(formatted)), options).embedding
                if (emb.isNotEmpty()) normalizeVectorL2(emb) else computeFallbackEmbedding(formatted)
            } catch (_: Throwable) {
                closeUnlocked()
                computeFallbackEmbedding(formatted)
            }
        }
    }
}

actual fun getVectorEmbeddingClient(): VectorEmbeddingClient = AndroidVectorEmbeddingClient()
