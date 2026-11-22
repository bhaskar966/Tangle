package com.bhaskar.tangle.data.inference

import cnames.structs.LiteRtLmConversation
import cnames.structs.LiteRtLmConversationConfig
import cnames.structs.LiteRtLmEngine
import cnames.structs.LiteRtLmEngineSettings
import cnames.structs.LiteRtLmJsonResponse
import cnames.structs.LiteRtLmSessionConfig
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceBackend
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.inference.iosLiteRtCacheDirPath
import com.bhaskar.tangle.domain.inference.iosModelsDirPath
import com.bhaskar.tangle.domain.inference.isIosSimulator
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.litertlm.kLiteRtLmStatusOk
import com.bhaskar.tangle.litertlm.litert_lm_conversation_config_create
import com.bhaskar.tangle.litertlm.litert_lm_conversation_config_delete
import com.bhaskar.tangle.litertlm.litert_lm_conversation_config_set_session_config
import com.bhaskar.tangle.litertlm.litert_lm_conversation_config_set_system_message
import com.bhaskar.tangle.litertlm.litert_lm_conversation_create
import com.bhaskar.tangle.litertlm.litert_lm_conversation_delete
import com.bhaskar.tangle.litertlm.litert_lm_conversation_send_message
import com.bhaskar.tangle.litertlm.litert_lm_engine_create
import com.bhaskar.tangle.litertlm.litert_lm_engine_delete
import com.bhaskar.tangle.litertlm.litert_lm_engine_settings_create
import com.bhaskar.tangle.litertlm.litert_lm_engine_settings_delete
import com.bhaskar.tangle.litertlm.litert_lm_engine_settings_set_cache_dir
import com.bhaskar.tangle.litertlm.litert_lm_engine_settings_set_max_num_tokens
import com.bhaskar.tangle.litertlm.litert_lm_get_last_error_message
import com.bhaskar.tangle.litertlm.litert_lm_json_response_delete
import com.bhaskar.tangle.litertlm.litert_lm_json_response_get_string
import com.bhaskar.tangle.litertlm.litert_lm_session_config_create
import com.bhaskar.tangle.litertlm.litert_lm_session_config_delete
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDefaults

@OptIn(ExperimentalForeignApi::class)
class IosInferenceClient : BaseOnDeviceInferenceClient() {
    private val mutex = Mutex()
    private var engine: CPointer<LiteRtLmEngine>? = null

    override var loadedRole: ModelRole? = null
        private set
    override var loadedModelPath: String? = null
        private set

    init {
        val saved = NSUserDefaults.standardUserDefaults.stringForKey(BACKEND_PREF_KEY)?.uppercase()
        preferredBackend = InferenceBackend.entries.firstOrNull { it.name == saved } ?: InferenceBackend.GPU
    }

    override suspend fun setPreferredBackend(backend: InferenceBackend) {
        NSUserDefaults.standardUserDefaults.setObject(backend.name, forKey = BACKEND_PREF_KEY)
        super.setPreferredBackend(backend)
    }

    private val modelsDir: String
        get() = iosModelsDirPath()

    private fun validFileNames(): List<String> {
        val fm = NSFileManager.defaultManager
        val dir = modelsDir
        val contents = fm.contentsOfDirectoryAtPath(dir, error = null)
        return contents
            ?.filterIsInstance<String>()
            ?.filter { !it.endsWith(".part") && fm.fileExistsAtPath("$dir/$it") }
            .orEmpty()
    }

    override val isAvailable: Boolean
        get() = ModelStatus.resolveLlmFileName(ModelRole.REASONING, validFileNames()) != null

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            try {
                val resolved = ModelStatus.resolveLlmFileName(role, validFileNames())
                if (resolved == null) {
                    evictUnlocked()
                    return@withLock InferenceResult.Unavailable("On-device model not found in $modelsDir")
                }
                val (resolvedRole, fileName) = resolved
                val targetPath = "$modelsDir/$fileName"

                val currentEngine = engine
                val activeEngine = if (currentEngine != null && loadedModelPath == targetPath) {
                    currentEngine
                } else {
                    evictUnlocked()
                    val cacheDir = iosLiteRtCacheDirPath()
                    // The iOS Simulator virtual Metal device does not support MTLResidencySet required by
                    // LiteRT-LM's GpuBackendMetal and aborts inside MTLDebugDevice if "gpu" is requested.
                    val gpuCandidate = if (preferredBackend == InferenceBackend.GPU && !isIosSimulator()) {
                        createEngine(targetPath, cacheDir, backend = "gpu")
                    } else {
                        null
                    }
                    val created = if (gpuCandidate != null) {
                        activeHardwareBackend = InferenceBackend.GPU
                        gpuCandidate
                    } else {
                        createEngine(targetPath, cacheDir, backend = "cpu")?.also {
                            activeHardwareBackend = InferenceBackend.CPU
                        }
                    } ?: return@withLock InferenceResult.Error(
                        IllegalStateException("Creating LiteRT-LM engine failed: ${lastErrorMessage()}")
                    )
                    engine = created
                    loadedRole = resolvedRole
                    loadedModelPath = targetPath
                    created
                }

                val conversation = memScoped {
                    val outSessionConfig = alloc<CPointerVar<LiteRtLmSessionConfig>>()
                    val outConversationConfig = alloc<CPointerVar<LiteRtLmConversationConfig>>()
                    val outConversation = alloc<CPointerVar<LiteRtLmConversation>>()
                    try {
                        if (litert_lm_session_config_create(outSessionConfig.ptr) != kLiteRtLmStatusOk) {
                            return@withLock InferenceResult.Error(
                                IllegalStateException("Creating LiteRT-LM session config failed: ${lastErrorMessage()}")
                            )
                        }
                        if (litert_lm_conversation_config_create(outConversationConfig.ptr) != kLiteRtLmStatusOk) {
                            return@withLock InferenceResult.Error(
                                IllegalStateException("Creating LiteRT-LM conversation config failed: ${lastErrorMessage()}")
                            )
                        }
                        val sessionConfig = outSessionConfig.value
                        val conversationConfig = outConversationConfig.value
                        litert_lm_conversation_config_set_session_config(conversationConfig, sessionConfig)
                        litert_lm_conversation_config_set_system_message(
                            conversationConfig,
                            textContents("You are a concise, accurate local assistant.").toString()
                        )
                        if (litert_lm_conversation_create(activeEngine, conversationConfig, outConversation.ptr) != kLiteRtLmStatusOk) {
                            return@withLock InferenceResult.Error(
                                IllegalStateException("Creating LiteRT-LM conversation failed: ${lastErrorMessage()}")
                            )
                        }
                        outConversation.value ?: return@withLock InferenceResult.Error(
                            IllegalStateException("Creating LiteRT-LM conversation returned null: ${lastErrorMessage()}")
                        )
                    } finally {
                        outConversationConfig.value?.let { litert_lm_conversation_config_delete(it) }
                        outSessionConfig.value?.let { litert_lm_session_config_delete(it) }
                    }
                }

                try {
                    val safePrompt = sanitizeForNativeJsonUtf8(prompt)
                    val userMessageJson = buildJsonObject {
                        put("role", "user")
                        put("content", textContents(safePrompt))
                    }.toString()

                    val responseJson = memScoped {
                        val outResponse = alloc<CPointerVar<LiteRtLmJsonResponse>>()
                        if (litert_lm_conversation_send_message(conversation, userMessageJson, null, null, outResponse.ptr) != kLiteRtLmStatusOk) {
                            return@withLock InferenceResult.Error(
                                IllegalStateException("Generating response failed: ${lastErrorMessage()}")
                            )
                        }
                        val response = outResponse.value ?: return@withLock InferenceResult.Error(
                            IllegalStateException("Empty response handle from LiteRT-LM: ${lastErrorMessage()}")
                        )
                        try {
                            val outJson = alloc<CPointerVar<ByteVar>>()
                            if (litert_lm_json_response_get_string(response, outJson.ptr) != kLiteRtLmStatusOk) {
                                return@withLock InferenceResult.Error(
                                    IllegalStateException("Reading response string failed: ${lastErrorMessage()}")
                                )
                            }
                            outJson.value?.toKString() ?: return@withLock InferenceResult.Error(
                                IllegalStateException("Empty response from LiteRT-LM: ${lastErrorMessage()}")
                            )
                        } finally {
                            litert_lm_json_response_delete(response)
                        }
                    }

                    val parsed = Json.parseToJsonElement(responseJson).jsonObject
                    val rawText = extractResponseText(parsed).trim()
                    InferenceResult.Success(rawText = rawText, toolInvocation = null)
                } finally {
                    litert_lm_conversation_delete(conversation)
                }
            } catch (e: Throwable) {
                evictUnlocked()
                InferenceResult.Error(e)
            }
        }
    }

    override suspend fun evictActiveModel() = withContext(Dispatchers.Default) {
        mutex.withLock {
            evictUnlocked()
        }
    }

    private fun evictUnlocked() {
        engine?.let { litert_lm_engine_delete(it) }
        engine = null
        loadedRole = null
        loadedModelPath = null
        activeHardwareBackend = null
    }

    private fun createEngine(modelPath: String, cacheDir: String, backend: String): CPointer<LiteRtLmEngine>? = memScoped {
        val outSettings = alloc<CPointerVar<LiteRtLmEngineSettings>>()
        if (litert_lm_engine_settings_create(modelPath, backend, null, null, outSettings.ptr) != kLiteRtLmStatusOk) {
            return null
        }
        val settings = outSettings.value ?: return null
        try {
            litert_lm_engine_settings_set_cache_dir(settings, cacheDir)
            litert_lm_engine_settings_set_max_num_tokens(settings, MAX_NUM_TOKENS)
            val outEngine = alloc<CPointerVar<LiteRtLmEngine>>()
            if (litert_lm_engine_create(settings, outEngine.ptr) != kLiteRtLmStatusOk) {
                return null
            }
            outEngine.value
        } finally {
            litert_lm_engine_settings_delete(settings)
        }
    }

    private fun textContents(text: String): JsonArray = buildJsonArray {
        addJsonObject {
            put("type", "text")
            put("text", text)
        }
    }

    private fun extractResponseText(json: JsonObject): String {
        return when (val content = json["content"]) {
            is JsonPrimitive -> content.contentOrNull.orEmpty()
            is JsonArray -> content
                .filterIsInstance<JsonObject>()
                .filter { (it["type"] as? JsonPrimitive)?.contentOrNull == "text" }
                .joinToString(separator = "") { (it["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
            else -> ""
        }
    }

    private fun lastErrorMessage(): String =
        litert_lm_get_last_error_message()?.toKString() ?: "unknown error"

    private companion object {
        const val MAX_NUM_TOKENS = 4096
        const val BACKEND_PREF_KEY = "tangle.litert.preferred_backend"
    }
}
