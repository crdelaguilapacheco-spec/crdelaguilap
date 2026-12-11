package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

private const val TAG = "OpenRouterRepo"
private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
private const val DEFAULT_OPENROUTER_MODEL = "openrouter/auto"
private const val MIN_USEFUL_PARTIAL_CHARS = 80

class OpenRouterTransientNetworkException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

interface OpenRouterDataSource {
    fun isConfigured(): Boolean
    suspend fun generateRoadmapStream(
        prompt: String,
        onPartialText: (String) -> Unit
    ): Pair<String, String>
}

class OpenRouterRepository : OpenRouterDataSource {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    override fun isConfigured(): Boolean {
        val key = BuildConfig.OPENROUTER_API_KEY
        return key.isNotBlank() && key != "MY_OPENROUTER_API_KEY"
    }

    override suspend fun generateRoadmapStream(
        prompt: String,
        onPartialText: (String) -> Unit
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.OPENROUTER_API_KEY
        if (!isConfigured()) {
            throw IllegalStateException(
                "Falta configurar OPENROUTER_API_KEY en el panel Secrets de AI Studio."
            )
        }

        try {
            return@withContext executeChatRequest(
                apiKey = apiKey,
                prompt = prompt,
                stream = true,
                onPartialText = onPartialText
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: OpenRouterTransientNetworkException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "OpenRouter SSE failed (${e.message}); retrying non-streaming request", e)
            return@withContext executeChatRequest(
                apiKey = apiKey,
                prompt = prompt,
                stream = false,
                onPartialText = onPartialText
            )
        }
    }

    private suspend fun executeChatRequest(
        apiKey: String,
        prompt: String,
        stream: Boolean,
        onPartialText: (String) -> Unit
    ): Pair<String, String> {
        val payload = JSONObject().apply {
            put("model", DEFAULT_OPENROUTER_MODEL)
            put("stream", stream)
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        }
                    )
                }
            )
        }

        val request = Request.Builder()
            .url(OPENROUTER_ENDPOINT)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("Connection", "close")
            .addHeader("HTTP-Referer", "https://skillforge.app")
            .addHeader("X-Title", "SkillForge")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val buffer = StringBuilder()
        var resolvedModel = DEFAULT_OPENROUTER_MODEL

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    val parsedMsg = runCatching {
                        JSONObject(errorBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    val detail = parsedMsg?.takeIf { it.isNotBlank() }
                        ?: errorBody.take(240).ifBlank { "HTTP ${response.code}" }
                    Log.e(TAG, "OpenRouter HTTP ${response.code}: $detail")
                    val prefix = when (response.code) {
                        401, 403 -> "Clave OPENROUTER_API_KEY inválida o sin permisos (${response.code})"
                        402 -> "Créditos insuficientes en OpenRouter (402)"
                        429 -> "Límite de tasa alcanzado en OpenRouter (429)"
                        else -> "Error de OpenRouter (${response.code})"
                    }
                    val message = "$prefix: $detail"
                    if (response.code == 429 || response.code >= 500) {
                        throw OpenRouterTransientNetworkException(message)
                    }
                    throw IllegalStateException(message)
                }

                val body = response.body
                    ?: throw OpenRouterTransientNetworkException("OpenRouter devolvió una respuesta vacía.")

                if (!stream) {
                    val rawJson = body.string()
                    val json = JSONObject(rawJson)
                    val modelName = json.optString("model")
                    if (modelName.isNotBlank()) {
                        resolvedModel = modelName
                    }
                    val content = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                        .trim()
                    if (content.isBlank()) {
                        throw OpenRouterTransientNetworkException("OpenRouter devolvió una respuesta vacía.")
                    }
                    onPartialText(content)
                    return content to resolvedModel
                }

                body.charStream().buffered().use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        currentCoroutineContext().ensureActive()
                        val trimmed = line.trim()
                        if (trimmed.startsWith("data:")) {
                            val data = trimmed.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            if (data.startsWith("{")) {
                                runCatching {
                                    val json = JSONObject(data)
                                    val modelName = json.optString("model")
                                    if (modelName.isNotBlank()) {
                                        resolvedModel = modelName
                                    }
                                    val choices = json.optJSONArray("choices")
                                    val first = choices?.optJSONObject(0)
                                    val delta = first?.optJSONObject("delta")?.optString("content")
                                    val message = first?.optJSONObject("message")?.optString("content")
                                    val chunk = delta?.takeIf { it.isNotEmpty() }
                                        ?: message?.takeIf { it.isNotEmpty() }
                                    if (!chunk.isNullOrEmpty()) {
                                        buffer.append(chunk)
                                        onPartialText(buffer.toString())
                                    }
                                }
                            }
                        } else if (trimmed.startsWith("{") && buffer.isEmpty()) {
                            runCatching {
                                val json = JSONObject(trimmed)
                                val modelName = json.optString("model")
                                if (modelName.isNotBlank()) {
                                    resolvedModel = modelName
                                }
                                val content = json.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("message")
                                    ?.optString("content")
                                if (!content.isNullOrBlank()) {
                                    buffer.append(content)
                                    onPartialText(buffer.toString())
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }

                val finalText = buffer.toString().trim()
                if (finalText.isBlank()) {
                    throw OpenRouterTransientNetworkException("OpenRouter devolvió una respuesta vacía.")
                }
                return finalText to resolvedModel
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            throw OpenRouterTransientNetworkException(
                "Sin conexión a internet para conectar con OpenRouter.",
                e
            )
        } catch (e: SocketTimeoutException) {
            val partial = buffer.toString().trim()
            if (partial.length >= MIN_USEFUL_PARTIAL_CHARS) {
                Log.w(TAG, "Returning partial OpenRouter response (${partial.length} chars) after timeout", e)
                return partial to resolvedModel
            }
            throw OpenRouterTransientNetworkException(
                "Tiempo de espera agotado al consultar OpenRouter.",
                e
            )
        } catch (e: SocketException) {
            val partial = buffer.toString().trim()
            if (partial.length >= MIN_USEFUL_PARTIAL_CHARS) {
                Log.w(TAG, "Returning partial OpenRouter response (${partial.length} chars) after socket abort", e)
                return partial to resolvedModel
            }
            throw OpenRouterTransientNetworkException(
                "Conexión interrumpida con OpenRouter: ${e.localizedMessage}",
                e
            )
        } catch (e: IOException) {
            val partial = buffer.toString().trim()
            if (partial.length >= MIN_USEFUL_PARTIAL_CHARS) {
                Log.w(TAG, "Returning partial OpenRouter response (${partial.length} chars) after IO error", e)
                return partial to resolvedModel
            }
            throw OpenRouterTransientNetworkException(
                "Error de red al consultar OpenRouter: ${e.localizedMessage}",
                e
            )
        }
    }
}
