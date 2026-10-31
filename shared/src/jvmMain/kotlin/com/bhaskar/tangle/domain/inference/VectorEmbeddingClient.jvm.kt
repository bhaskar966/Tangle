package com.bhaskar.tangle.domain.inference

import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class JvmVectorEmbeddingClient : VectorEmbeddingClient {
    private val modelsDir = File(System.getProperty("user.home"), ".tangle/models")
    private var engine: EmbeddingEngine? = null
    private var activeModelPath: String? = null
    private val mutex = Mutex()

    private fun resolveEmbeddingModelFile(): File? {
        val validNames = modelsDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
            ?.map { it.name }
            .orEmpty()
        val fileName = ModelStatus.findEmbeddingFileName(validNames) ?: return null
        return File(modelsDir, fileName)
    }

    override suspend fun getEmbedding(text: String): FloatArray = withContext(Dispatchers.IO) {
        mutex.withLock {
            val modelFile = resolveEmbeddingModelFile()
            if (modelFile == null) {
                engine = null
                activeModelPath = null
                return@withLock computeFallbackEmbedding(text)
            }
            try {
                if (engine == null || activeModelPath != modelFile.absolutePath) {
                    engine = EmbeddingEngine(EmbeddingEngineConfig(modelPath = modelFile.absolutePath)).also {
                        it.initialize()
                    }
                    activeModelPath = modelFile.absolutePath
                }
                val emb = engine?.computeEmbedding(listOf(InputData.Text(text)))?.embedding
                if (emb != null && emb.isNotEmpty()) emb else computeFallbackEmbedding(text)
            } catch (_: Throwable) {
                engine = null
                activeModelPath = null
                computeFallbackEmbedding(text)
            }
        }
    }
}

actual fun getVectorEmbeddingClient(): VectorEmbeddingClient = JvmVectorEmbeddingClient()
