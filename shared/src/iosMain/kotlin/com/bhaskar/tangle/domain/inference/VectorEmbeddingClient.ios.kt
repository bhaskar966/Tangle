package com.bhaskar.tangle.domain.inference

import cnames.structs.LiteRtLmEmbeddingEngine
import cnames.structs.LiteRtLmEmbeddingEngineSettings
import cnames.structs.LiteRtLmEmbeddingResponse
import cnames.structs.LiteRtLmInputData
import com.bhaskar.tangle.litertlm.kLiteRtLmInputDataTypeText
import com.bhaskar.tangle.litertlm.kLiteRtLmStatusOk
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_compute_embedding
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_create
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_delete
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_settings_create
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_settings_delete
import com.bhaskar.tangle.litertlm.litert_lm_embedding_engine_settings_set_cache_dir
import com.bhaskar.tangle.litertlm.litert_lm_embedding_response_delete
import com.bhaskar.tangle.litertlm.litert_lm_embedding_response_get_size
import com.bhaskar.tangle.litertlm.litert_lm_embedding_response_get_values
import com.bhaskar.tangle.litertlm.litert_lm_input_data_create
import com.bhaskar.tangle.litertlm.litert_lm_input_data_delete
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.posix.size_tVar

@OptIn(ExperimentalForeignApi::class)
class IosVectorEmbeddingClient : VectorEmbeddingClient {
    private val mutex = Mutex()
    private var engine: CPointer<LiteRtLmEmbeddingEngine>? = null
    private var activeModelPath: String? = null

    private fun resolveEmbeddingModelPath(): String? {
        val fm = NSFileManager.defaultManager
        val dir = iosModelsDirPath()
        val validNames = fm.contentsOfDirectoryAtPath(dir, error = null)
            ?.filterIsInstance<String>()
            ?.filter { !it.endsWith(".part") && fm.fileExistsAtPath("$dir/$it") }
            .orEmpty()
        val fileName = ModelStatus.findEmbeddingFileName(validNames) ?: return null
        return "$dir/$fileName"
    }

    override suspend fun getEmbedding(text: String): FloatArray =
        getEmbedding(text, EmbeddingTask.DOCUMENT)

    override suspend fun getEmbedding(text: String, task: EmbeddingTask): FloatArray = withContext(Dispatchers.Default) {
        val formattedText = formatForEmbeddingGemma2(text, task)
        mutex.withLock {
            val modelPath = resolveEmbeddingModelPath()
            if (modelPath == null) {
                engine?.let { litert_lm_embedding_engine_delete(it) }
                engine = null
                activeModelPath = null
                return@withLock computeFallbackEmbedding(formattedText)
            }
            try {
                val currentEngine = engine
                val activeEngine = if (currentEngine != null && activeModelPath == modelPath) {
                    currentEngine
                } else {
                    engine?.let { litert_lm_embedding_engine_delete(it) }
                    engine = null
                    activeModelPath = null
                    val cacheDir = iosLiteRtCacheDirPath()
                    // Match Android/Desktop EmbeddingEngineConfig default (Backend.CPU / XNNPACK).
                    // Using CPU avoids initializing a second Metal ResidencySet that asserts on iOS Simulator
                    // (`-[MTLDebugDevice newResidencySetWithDescriptor:error:]`) or competes with the LLM engine.
                    val created = createEmbeddingEngine(modelPath, cacheDir, "cpu")
                        ?: (if (!isIosSimulator()) createEmbeddingEngine(modelPath, cacheDir, "gpu") else null)
                        ?: return@withLock computeFallbackEmbedding(formattedText)
                    engine = created
                    activeModelPath = modelPath
                    created
                }

                val utf8Bytes = formattedText.encodeToByteArray()
                if (utf8Bytes.isEmpty()) {
                    return@withLock computeFallbackEmbedding(formattedText)
                }

                val computed = memScoped {
                    val outInput = alloc<CPointerVar<LiteRtLmInputData>>()
                    val inputStatus = utf8Bytes.usePinned { pinned ->
                        litert_lm_input_data_create(
                            kLiteRtLmInputDataTypeText,
                            pinned.addressOf(0),
                            utf8Bytes.size.toULong(),
                            outInput.ptr
                        )
                    }
                    if (inputStatus != kLiteRtLmStatusOk) return@memScoped null
                    val inputData = outInput.value ?: return@memScoped null
                    try {
                        val inputsArray = allocArray<CPointerVar<LiteRtLmInputData>>(1)
                        inputsArray[0] = inputData
                        val outResponse = alloc<CPointerVar<LiteRtLmEmbeddingResponse>>()
                        if (litert_lm_embedding_engine_compute_embedding(
                                activeEngine,
                                inputsArray,
                                1u,
                                null,
                                outResponse.ptr
                            ) != kLiteRtLmStatusOk
                        ) {
                            return@memScoped null
                        }
                        val response = outResponse.value ?: return@memScoped null
                        try {
                            val outSize = alloc<size_tVar>()
                            val outValues = alloc<CPointerVar<FloatVar>>()
                            if (litert_lm_embedding_response_get_size(response, outSize.ptr) != kLiteRtLmStatusOk) {
                                return@memScoped null
                            }
                            if (litert_lm_embedding_response_get_values(response, outValues.ptr) != kLiteRtLmStatusOk) {
                                return@memScoped null
                            }
                            val size = outSize.value.toInt()
                            val valuesPtr = outValues.value ?: return@memScoped null
                            if (size <= 0) return@memScoped null
                            FloatArray(size) { idx -> valuesPtr[idx] }
                        } finally {
                            litert_lm_embedding_response_delete(response)
                        }
                    } finally {
                        litert_lm_input_data_delete(inputData)
                    }
                }
                if (computed != null && computed.isNotEmpty()) normalizeVectorL2(computed) else computeFallbackEmbedding(formattedText)
            } catch (_: Throwable) {
                engine?.let { litert_lm_embedding_engine_delete(it) }
                engine = null
                activeModelPath = null
                computeFallbackEmbedding(formattedText)
            }
        }
    }

    private fun createEmbeddingEngine(
        modelPath: String,
        cacheDir: String,
        backend: String
    ): CPointer<LiteRtLmEmbeddingEngine>? = memScoped {
        val outSettings = alloc<CPointerVar<LiteRtLmEmbeddingEngineSettings>>()
        if (litert_lm_embedding_engine_settings_create(modelPath, backend, null, null, outSettings.ptr) != kLiteRtLmStatusOk) {
            return null
        }
        val settings = outSettings.value ?: return null
        try {
            litert_lm_embedding_engine_settings_set_cache_dir(settings, cacheDir)
            val outEngine = alloc<CPointerVar<LiteRtLmEmbeddingEngine>>()
            if (litert_lm_embedding_engine_create(settings, outEngine.ptr) != kLiteRtLmStatusOk) {
                return null
            }
            outEngine.value
        } finally {
            litert_lm_embedding_engine_settings_delete(settings)
        }
    }
}

actual fun getVectorEmbeddingClient(): VectorEmbeddingClient = IosVectorEmbeddingClient()
