package com.example.data

import android.util.Log
import com.example.model.GroundedResult
import com.example.model.GroundedSource
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "SearchGroundingRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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
)

interface SkillSearchDataSource {
    suspend fun searchGroundedStream(
        query: String,
        onPartialText: (String) -> Unit
    ): GroundedResult
}

class SearchGroundingRepository : SkillSearchDataSource {

    private val sharedInstruction = content {
        text(
            "Eres un asistente técnico conciso y preciso dentro de SkillForge. " +
                "Responde siempre en español. Utiliza Google Search Grounding al responder " +
                "preguntas sobre google-gemini/gemini-skills, gemini-api-cli, la API Interactions " +
                "de Gemini, gemini-omni-1.2-flash o los modelos Gemini 4. Incluye comandos claros, " +
                "ejemplos prácticos y datos verificados."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = sharedInstruction
        )

    private val primaryModel by lazy {
        createModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is java.io.IOException) {
            return true
        }
        val cause = e.cause
        if (cause is java.io.IOException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                "connection abort" in message ||
                "socket" in message ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        val msg = e.message.orEmpty().lowercase()
        return "connection abort" in msg || "software caused" in msg || "timeout" in msg
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryModel, PRIMARY_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, FALLBACK_MODEL)
        }
    }

    override suspend fun searchGroundedStream(
        query: String,
        onPartialText: (String) -> Unit
    ): GroundedResult {
        try {
            return runWithFallback { model, modelName ->
                val accumulatedText = StringBuilder()
                val searchQueries = linkedSetOf<String>()
                val sourcesMap = linkedMapOf<String, GroundedSource>()
                var lastEmitMs = 0L

                model.generateContentStream(query).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulatedText.append(delta)
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 100L || lastEmitMs == 0L) {
                            lastEmitMs = now
                            onPartialText(accumulatedText.toString())
                        }
                    }
                    val metadata = chunk.candidates.firstOrNull()?.groundingMetadata
                    if (metadata != null) {
                        metadata.webSearchQueries.forEach { q ->
                            if (q.isNotBlank()) searchQueries.add(q)
                        }
                        metadata.groundingChunks.forEach { groundingChunk ->
                            val web = groundingChunk.web
                            val uri = web?.uri
                            if (!uri.isNullOrBlank()) {
                                val title = web.title?.takeIf { it.isNotBlank() } ?: uri
                                sourcesMap[uri] = GroundedSource(title = title, uri = uri)
                            }
                        }
                    }
                }

                val finalText = accumulatedText.toString().trim()
                if (finalText.isBlank()) {
                    throw IllegalStateException("El modelo devolvió una respuesta vacía.")
                }

                GroundedResult(
                    text = finalText,
                    searchQueries = searchQueries.toList(),
                    sources = sourcesMap.values.toList(),
                    modelUsed = modelName
                )
            }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val raw = e.localizedMessage.orEmpty()
            val lower = raw.lowercase()
            val friendly = when {
                "app check" in lower || "403" in lower ->
                    "Error de verificación App Check (403). Si instalaste una compilación debug en un teléfono físico sin token de depuración registrado, usa una compilación release o registra el token en Firebase App Check. Detalle: $raw"
                "unknownhost" in lower || "unable to resolve host" in lower || "network" in lower ->
                    "Sin conexión a internet para consultar Google Search Grounding. Verifica tu red."
                else -> raw.ifBlank { "Error al consultar Firebase AI Logic." }
            }
            Log.e(TAG, "Search grounding failed: $raw", e)
            throw IllegalStateException(friendly, e)
        }
    }
}
