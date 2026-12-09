package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

private const val TAG = "OpenRouterRepo"
private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
private const val DEFAULT_OPENROUTER_MODEL = "openrouter/auto"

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

        val payload = JSONObject().apply {
            put("model", DEFAULT_OPENROUTER_MODEL)
            put("stream", true)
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
            .addHeader("HTTP-Referer", "https://skillforge.app")
            .addHeader("X-Title", "SkillForge")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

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
                    throw IllegalStateException("$prefix: $detail")
                }

                val body = response.body
                    ?: throw IllegalStateException("OpenRouter devolvió una respuesta vacía.")

                val buffer = StringBuilder()
                var resolvedModel = DEFAULT_OPENROUTER_MODEL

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
                    throw IllegalStateException("OpenRouter devolvió una respuesta vacía.")
                }
                finalText to resolvedModel
            }
        } catch (e: UnknownHostException) {
            throw IllegalStateException("Sin conexión a internet para conectar con OpenRouter.", e)
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException("Tiempo de espera agotado al consultar OpenRouter.", e)
        } catch (e: IOException) {
            throw IllegalStateException("Error de red al consultar OpenRouter: ${e.localizedMessage}", e)
        }
    }
}
