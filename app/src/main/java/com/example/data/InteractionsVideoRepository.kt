package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.model.GeneratedVideoClip
import com.example.model.VideoAspectRatio
import com.example.model.VideoResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "InteractionsVideoRepo"
private const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
private const val MODEL_OMNI_VIDEO = "gemini-omni-1.2-flash"
private const val MAX_IMAGE_EDGE_PX = 1280
private const val POLL_INTERVAL_MS = 2_500L
private const val MAX_POLL_ATTEMPTS = 48

interface VideoAnimationDataSource {
    suspend fun generateVideoFromPhoto(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip
}

class InteractionsVideoRepository(
    private val context: Context
) : VideoAnimationDataSource {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun generateVideoFromPhoto(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            throw IllegalStateException(
                "Falta configurar GEMINI_API_KEY en el panel Secrets de AI Studio para generar video con la API Interactions ($MODEL_OMNI_VIDEO)."
            )
        }

        val clampedDuration = durationSeconds.coerceIn(3, 20)

        onProgressUpdate(0.15f, "Codificando foto de referencia…")
        val imageBase64 = encodePhotoToBase64(photoUri)

        onProgressUpdate(
            0.32f,
            "Enviando solicitud a $MODEL_OMNI_VIDEO (${aspectRatio.apiValue}, ${resolution.apiValue}, ${clampedDuration}s)…"
        )
        val payload = buildInteractionPayload(
            imageBase64 = imageBase64,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = clampedDuration,
            resolution = resolution
        )

        val request = Request.Builder()
            .url(INTERACTIONS_ENDPOINT)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        var responseJson = executeJsonRequest(request)
        var interactionId = responseJson.optString("id").takeIf { it.isNotBlank() }
        var status = responseJson.optString("status").lowercase()

        var attempts = 0
        while (status in setOf("in_progress", "running", "pending", "processing") &&
            interactionId != null &&
            attempts < MAX_POLL_ATTEMPTS
        ) {
            currentCoroutineContext().ensureActive()
            attempts++
            val progress = (0.35f + (attempts.toFloat() / MAX_POLL_ATTEMPTS) * 0.52f).coerceAtMost(0.88f)
            onProgressUpdate(
                progress,
                "Renderizando video ${aspectRatio.apiValue} • ${resolution.apiValue} (${clampedDuration}s) — paso $attempts…"
            )
            delay(POLL_INTERVAL_MS)
            val pollRequest = Request.Builder()
                .url("$INTERACTIONS_ENDPOINT/$interactionId")
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()
            responseJson = executeJsonRequest(pollRequest)
            status = responseJson.optString("status").lowercase()
        }

        if (status == "failed" || status == "error" || status == "cancelled") {
            val errorObj = responseJson.optJSONObject("error")
            val errMsg = errorObj?.optString("message").orEmpty()
                .ifBlank { "La generación del video falló con estado: $status" }
            throw IllegalStateException(errMsg)
        }

        onProgressUpdate(0.92f, "Descargando y guardando el video generado…")
        val videoBytes = extractVideoBytes(responseJson, apiKey)
        val outputDir = File(context.filesDir, "generated_videos").apply { mkdirs() }
        val clipId = "clip_${System.currentTimeMillis()}"
        val outputFile = File(outputDir, "$clipId.mp4")
        outputFile.writeBytes(videoBytes)

        onProgressUpdate(1.0f, "¡Video listo!")

        GeneratedVideoClip(
            id = clipId,
            localFilePath = outputFile.absolutePath,
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = clampedDuration,
            resolution = resolution,
            interactionId = interactionId
        )
    }

    private fun buildInteractionPayload(
        imageBase64: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution
    ): JSONObject {
        val imagePart = JSONObject().apply {
            put("type", "image")
            put("mime_type", "image/jpeg")
            put("data", imageBase64)
        }
        val textPart = JSONObject().apply {
            put("type", "text")
            put(
                "text",
                "Animate this reference photo into a smooth ${aspectRatio.apiValue} video (${durationSeconds}s). $prompt"
            )
        }
        val inputArray = JSONArray().apply {
            put(imagePart)
            put(textPart)
        }
        val responseFormat = JSONObject().apply {
            put("type", "video")
            put("aspect_ratio", aspectRatio.apiValue)
            put("resolution", resolution.apiValue)
            put("duration", "${durationSeconds}s")
            put("delivery", "inline")
        }
        return JSONObject().apply {
            put("model", MODEL_OMNI_VIDEO)
            put("input", inputArray)
            put("response_format", responseFormat)
        }
    }

    private fun executeJsonRequest(request: Request): JSONObject {
        try {
            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsedMessage = runCatching {
                        JSONObject(bodyString).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    val detail = parsedMessage?.takeIf { it.isNotBlank() }
                        ?: bodyString.take(300).ifBlank { "HTTP ${response.code}" }
                    Log.e(TAG, "Interactions API HTTP ${response.code}: $detail")
                    val friendlyPrefix = when (response.code) {
                        401, 403 -> "Acceso denegado por la API (${response.code}). Verifica que tu clave GEMINI_API_KEY sea válida y tenga permisos para $MODEL_OMNI_VIDEO"
                        404 -> "Modelo o endpoint no disponible (${response.code})"
                        429 -> "Límite de solicitudes excedido (${response.code}). Espera unos segundos e inténtalo de nuevo"
                        500, 503, 504 -> "Servicio temporalmente saturado (${response.code}). Reintenta en un momento"
                        else -> "Error de la API Interactions (${response.code})"
                    }
                    throw IllegalStateException("$friendlyPrefix: $detail")
                }
                if (bodyString.isBlank()) {
                    throw IllegalStateException("La API Interactions devolvió una respuesta vacía.")
                }
                return JSONObject(bodyString)
            }
        } catch (e: UnknownHostException) {
            throw IllegalStateException("Sin conexión a internet. Verifica tu red móvil o Wi-Fi.", e)
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException("Tiempo de espera agotado al conectar con la API de video.", e)
        } catch (e: IOException) {
            throw IllegalStateException("Error de red al comunicarse con la API: ${e.localizedMessage}", e)
        }
    }

    private fun extractVideoBytes(responseJson: JSONObject, apiKey: String): ByteArray {
        val steps = responseJson.optJSONArray("steps")
        if (steps != null) {
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                val stepType = step.optString("type")
                if (stepType == "model_output" || stepType.isBlank()) {
                    val content = step.optJSONArray("content") ?: continue
                    findVideoInContentArray(content, apiKey)?.let { return it }
                }
            }
        }

        val outputs = responseJson.optJSONArray("outputs")
        if (outputs != null) {
            findVideoInContentArray(outputs, apiKey)?.let { return it }
        }

        val outputVideo = responseJson.optJSONObject("output_video")
        if (outputVideo != null) {
            extractVideoFromNode(outputVideo, apiKey)?.let { return it }
        }

        throw IllegalStateException(
            "La interacción finalizó sin contenido de video. Verifica la disponibilidad de $MODEL_OMNI_VIDEO."
        )
    }

    private fun findVideoInContentArray(array: JSONArray, apiKey: String): ByteArray? {
        for (j in 0 until array.length()) {
            val item = array.optJSONObject(j) ?: continue
            val itemType = item.optString("type")
            val mimeType = item.optString("mime_type")
            if (itemType == "video" || mimeType.startsWith("video/")) {
                extractVideoFromNode(item, apiKey)?.let { return it }
            }
        }
        return null
    }

    private fun extractVideoFromNode(node: JSONObject, apiKey: String): ByteArray? {
        val base64Data = node.optString("data")
        if (base64Data.isNotBlank()) {
            return Base64.decode(base64Data, Base64.DEFAULT)
        }
        val uri = node.optString("uri")
        if (uri.isNotBlank()) {
            val downloadReq = Request.Builder()
                .url(uri)
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()
            client.newCall(downloadReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("No se pudo descargar el video generado (${resp.code}).")
                }
                return resp.body?.bytes()
                    ?: throw IllegalStateException("El archivo de video descargado está vacío.")
            }
        }
        return null
    }

    private fun encodePhotoToBase64(uri: Uri): String {
        val scaledBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { decodeForUploadWithImageDecoder(uri) }.getOrNull()
        } else {
            null
        } ?: decodeForUploadWithBitmapFactory(uri)

        val out = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        scaledBitmap.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun decodeForUploadWithImageDecoder(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("Requires API 28+")
        }
        val source = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            ImageDecoder.createSource(File(uri.path!!))
        } else {
            ImageDecoder.createSource(context.contentResolver, uri)
        }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxEdge = max(info.size.width, info.size.height)
            if (maxEdge > MAX_IMAGE_EDGE_PX && maxEdge > 0) {
                val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }

    private fun decodeForUploadWithBitmapFactory(uri: Uri): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException("No se pudo leer la foto seleccionada.")

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            throw IllegalStateException("El archivo seleccionado no pudo decodificarse como imagen.")
        }

        var sampleSize = 1
        val maxOrigEdge = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxOrigEdge / sampleSize > MAX_IMAGE_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = openUriStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("El archivo seleccionado no pudo decodificarse como imagen.")

        val maxEdge = max(decoded.width, decoded.height)
        return if (maxEdge > MAX_IMAGE_EDGE_PX) {
            val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
    }

    private fun openUriStream(uri: Uri) =
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            File(uri.path!!).inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
                ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        }
}
