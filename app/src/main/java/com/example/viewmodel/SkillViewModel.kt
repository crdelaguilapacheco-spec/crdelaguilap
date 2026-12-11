package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.OpenRouterDataSource
import com.example.data.OpenRouterRepository
import com.example.data.OpenRouterTransientNetworkException
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.IOException

private const val TAG = "SkillViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "connection abort",
    "software caused",
    "socket"
)

enum class RoadmapLevel(val label: String, val promptDescriptor: String) {
    BEGINNER("Principiante", "principiante desde cero"),
    INTERMEDIATE("Intermedio", "intermedio con bases previas"),
    ADVANCED("Avanzado", "avanzado enfocado en maestría y arquitectura")
}

enum class AiProvider(val label: String) {
    GEMINI_FIREBASE("Firebase AI (Gemini)"),
    OPENROUTER("OpenRouter API")
}

sealed interface SkillUiState {
    data object Idle : SkillUiState
    data object Loading : SkillUiState
    data class Streaming(val partialResponse: String) : SkillUiState
    data class Success(val responseText: String, val modelUsed: String) : SkillUiState
    data class Error(val message: String) : SkillUiState
}

data class SkillState(
    val prompt: String = "",
    val level: RoadmapLevel = RoadmapLevel.BEGINNER,
    val provider: AiProvider = AiProvider.GEMINI_FIREBASE,
    val isOpenRouterConfigured: Boolean = false,
    val uiState: SkillUiState = SkillUiState.Idle
)

class SkillViewModel internal constructor(
    application: Application,
    private val openRouterRepository: OpenRouterDataSource,
    private val firebaseFallbackOverride: (suspend (String, (String) -> Unit) -> Pair<String, String>)? = null
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        openRouterRepository = OpenRouterRepository(),
        firebaseFallbackOverride = null
    )

    private val _state = MutableStateFlow(
        SkillState(
            provider = if (openRouterRepository.isConfigured()) {
                AiProvider.OPENROUTER
            } else {
                AiProvider.GEMINI_FIREBASE
            },
            isOpenRouterConfigured = openRouterRepository.isConfigured()
        )
    )
    val state: StateFlow<SkillState> = _state.asStateFlow()

    private var generationJob: Job? = null

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    fun onPromptChanged(newPrompt: String) {
        _state.update { it.copy(prompt = newPrompt) }
    }

    fun onLevelSelected(level: RoadmapLevel) {
        _state.update { it.copy(level = level) }
    }

    fun onProviderSelected(provider: AiProvider) {
        _state.update { it.copy(provider = provider) }
    }

    fun clearRoadmap() {
        generationJob?.cancel()
        _state.update { it.copy(prompt = "", uiState = SkillUiState.Idle) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException ||
            e is QuotaExceededException ||
            e is OpenRouterTransientNetworkException ||
            e is IOException ||
            e.cause is IOException
        ) {
            return true
        }
        val msg = e.message.orEmpty().lowercase()
        if (e is ServerException) {
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in msg }
        }
        return TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in msg }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryModel, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, "gemini-3.5-flash-lite")
        }
    }

    fun generateRoadmap(customTopic: String? = null) {
        val topic = (customTopic ?: _state.value.prompt).trim()
        if (topic.isEmpty()) return

        val level = _state.value.level
        val roadmapPrompt = buildString {
            appendLine("Eres un mentor educativo experto. Crea una ruta de aprendizaje práctica y bien estructurada en español.")
            appendLine("Tema o habilidad: \"$topic\"")
            appendLine("Nivel del estudiante: ${level.promptDescriptor}")
            appendLine()
            appendLine("Organiza la respuesta usando encabezados Markdown (#, ##) y listas claras con:")
            appendLine("## 1. Objetivo y requisitos previos")
            appendLine("## 2. Fases de aprendizaje (4 etapas progresivas con duración estimada)")
            appendLine("## 3. Proyectos prácticos recomendados")
            appendLine("## 4. Errores comunes a evitar y mejores prácticas")
            appendLine("## 5. Recursos y herramientas clave para practicar")
        }

        _state.update {
            it.copy(
                prompt = customTopic ?: it.prompt,
                uiState = SkillUiState.Loading
            )
        }

        launchStreamingInference(roadmapPrompt)
    }

    fun generateContent(customPrompt: String? = null) {
        val activePrompt = (customPrompt ?: _state.value.prompt).trim()
        if (activePrompt.isEmpty()) return

        _state.update {
            it.copy(
                prompt = customPrompt ?: it.prompt,
                uiState = SkillUiState.Loading
            )
        }

        launchStreamingInference(activePrompt)
    }

    private suspend fun generateViaFirebaseAi(
        fullPrompt: String,
        onPartial: (String) -> Unit
    ): Pair<String, String> {
        firebaseFallbackOverride?.let { override ->
            return override(fullPrompt, onPartial)
        }
        var usedModel = "gemini-4-hydrogen"
        val fullText = runWithFallback { model, modelName ->
            usedModel = modelName
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
        return fullText to usedModel
    }

    private fun launchStreamingInference(fullPrompt: String) {
        generationJob?.cancel()
        val chosenProvider = _state.value.provider
        generationJob = viewModelScope.launch {
            try {
                var usedModelName = "gemini-4-hydrogen"
                var lastEmitMs = 0L
                fun emitStreamingThrottled(text: String) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L || lastEmitMs == 0L) {
                        lastEmitMs = now
                        _state.update { st ->
                            st.copy(uiState = SkillUiState.Streaming(text))
                        }
                    }
                }

                val fullText = if (chosenProvider == AiProvider.OPENROUTER) {
                    try {
                        val (text, model) = openRouterRepository.generateRoadmapStream(fullPrompt) { partial ->
                            emitStreamingThrottled(partial)
                        }
                        usedModelName = model
                        text
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!isTransientAiFailure(e)) {
                            throw e
                        }
                        currentCoroutineContext().ensureActive()
                        Log.w(TAG, "OpenRouter transient failure (${e.message}); falling back to Firebase AI", e)
                        _state.update { st -> st.copy(uiState = SkillUiState.Loading) }
                        val (fallbackText, fallbackModelName) = generateViaFirebaseAi(fullPrompt) { partial ->
                            emitStreamingThrottled(partial)
                        }
                        usedModelName = fallbackModelName
                        fallbackText
                    }
                } else {
                    val (text, modelName) = generateViaFirebaseAi(fullPrompt) { partial ->
                        emitStreamingThrottled(partial)
                    }
                    usedModelName = modelName
                    text
                }

                if (fullText.isNotBlank()) {
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, fullText)
                    }
                    _state.update {
                        it.copy(uiState = SkillUiState.Success(fullText, usedModelName))
                    }
                } else {
                    _state.update {
                        it.copy(uiState = SkillUiState.Error("El modelo devolvió una respuesta vacía."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini API request timed out", e)
                _state.update {
                    it.copy(uiState = SkillUiState.Error("Se agotó el tiempo de espera de la API. Inténtalo de nuevo."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini API interaction failed", e)
                val raw = e.localizedMessage.orEmpty()
                val friendly = if ("403" in raw || "app check" in raw.lowercase()) {
                    "Error de verificación App Check (403). Verifica la configuración de Firebase. Detalle: $raw"
                } else {
                    raw.ifBlank { "No se pudo completar la interacción con Gemini." }
                }
                _state.update {
                    it.copy(uiState = SkillUiState.Error(friendly))
                }
            }
        }
    }

    companion object {
        val suggestedTopics = listOf(
            "Jetpack Compose y Material 3",
            "Kotlin Coroutines y Flow",
            "IA Generativa con Gemini",
            "Arquitectura Clean y MVVM",
            "Python para Ciencia de Datos"
        )
    }
}
