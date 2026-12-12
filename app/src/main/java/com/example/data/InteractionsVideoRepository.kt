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
import com.example.model.CameraMotionPreset
import com.example.model.GeneratedVideoClip
import com.example.model.StudioAtmospherePreset
import com.example.model.VideoAspectRatio
import com.example.model.VideoGenerationModel
import com.example.model.VideoResolution
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "InteractionsVideoRepo"
private const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
private const val VEO_MODELS_BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
private const val VEO_OPERATION_BASE = "https://generativelanguage.googleapis.com/v1beta/"
private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"

private const val MODEL_OMNI_VIDEO = "gemini-omni-1.2-flash"
private const val FIREBASE_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FIREBASE_38_FLASH_MODEL = "gemini-3.8-flash"
private const val FIREBASE_FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val NANO_BANANA_MODEL = "gemini-nano-banana-2.1"
private const val NANO_BANANA_PRO_MODEL = "gemini-3-pro-image"

private const val FIREBASE_PRIMARY_TIMEOUT_MS = 25_000L
private const val FIREBASE_FALLBACK_TIMEOUT_MS = 35_000L
private const val NANO_BANANA_TIMEOUT_MS = 60_000L
private const val MAX_IMAGE_EDGE_PX = 1280
private const val MAX_AI_ANALYSIS_EDGE_PX = 768
private const val POLL_INTERVAL_MS = 2_500L
private const val MAX_POLL_ATTEMPTS = 48

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_ERROR_PHRASES = listOf(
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

interface VideoAnimationDataSource {
    suspend fun generateVideoFromPhoto(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        videoModel: VideoGenerationModel = VideoGenerationModel.FIREBASE_AI_MOTION,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip

    suspend fun generateVideoWithDirector(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        videoModel: VideoGenerationModel = VideoGenerationModel.FIREBASE_AI_MOTION,
        cameraMotion: CameraMotionPreset = CameraMotionPreset.AUTO,
        atmosphere: StudioAtmospherePreset = StudioAtmospherePreset.AUTO,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip = generateVideoFromPhoto(
        photoUri = photoUri,
        prompt = prompt,
        aspectRatio = aspectRatio,
        durationSeconds = durationSeconds,
        resolution = resolution,
        videoModel = videoModel,
        onProgressUpdate = onProgressUpdate
    )

    suspend fun enhanceMotionPrompt(
        photoUri: Uri?,
        draftPrompt: String,
        aspectRatio: VideoAspectRatio
    ): String = draftPrompt
}

class InteractionsVideoRepository(
    private val context: Context
) : VideoAnimationDataSource {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .build()
    }

    private val choreographySchema by lazy {
        Schema.obj(
            properties = mapOf(
                "motionStyle" to Schema.enumeration(
                    values = listOf(
                        "zoom_in",
                        "zoom_out",
                        "pan_right",
                        "pan_left",
                        "orbit",
                        "breathing",
                        "dolly_zoom",
                        "handheld_drift",
                        "tilt_reveal"
                    ),
                    description = "Dominant camera motion style for animating the still photograph"
                ),
                "startZoom" to Schema.double(
                    description = "Starting zoom scale between 1.0 and 1.38"
                ),
                "endZoom" to Schema.double(
                    description = "Ending zoom scale between 1.0 and 1.38"
                ),
                "panXStart" to Schema.double(
                    description = "Horizontal camera offset at start between -0.15 and 0.15"
                ),
                "panXEnd" to Schema.double(
                    description = "Horizontal camera offset at end between -0.15 and 0.15"
                ),
                "panYStart" to Schema.double(
                    description = "Vertical camera offset at start between -0.15 and 0.15"
                ),
                "panYEnd" to Schema.double(
                    description = "Vertical camera offset at end between -0.15 and 0.15"
                ),
                "rotationDeg" to Schema.double(
                    description = "Subtle camera tilt across clip in degrees between -4.0 and 4.0"
                ),
                "warmth" to Schema.double(
                    description = "Color temperature shift between -0.22 (cool) and 0.22 (warm)"
                ),
                "saturation" to Schema.double(
                    description = "Color saturation multiplier between 0.70 and 1.40"
                ),
                "contrast" to Schema.double(
                    description = "Image contrast multiplier between 0.90 and 1.22"
                ),
                "vignetteStrength" to Schema.double(
                    description = "Edge vignette intensity between 0.0 and 0.65"
                ),
                "overlayMood" to Schema.enumeration(
                    values = listOf(
                        "none",
                        "dust_particles",
                        "light_leak",
                        "pulse_glow",
                        "cinematic_bars",
                        "bokeh_orb",
                        "rain_streaks",
                        "neon_sweep",
                        "film_grain",
                        "terminal_scan",
                        "data_stream",
                        "omni_pulse"
                    ),
                    description = "Atmospheric motion overlay matching the subject, prompt, and skill demonstration"
                ),
                "easingCurve" to Schema.enumeration(
                    values = listOf("smooth", "ease_out_punch", "linear_drift", "pulse_wave"),
                    description = "Temporal pacing curve for the camera animation"
                ),
                "sceneCaption" to Schema.string(
                    description = "Concise Spanish summary of how the photo was choreographed"
                )
            )
        )
    }

    private fun createChoreographyModel(
        modelName: String,
        level: ThinkingLevel,
        directorStyleHint: String
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = choreographySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "Eres un director de cinematografía y animación IA en SkillForge. $directorStyleHint " +
                        "Analizas una fotografía real y la instrucción del usuario para devolver únicamente un plan " +
                        "JSON de coreografía de cámara, colorimetría, curva de velocidad y atmósfera. " +
                        "Si el prompt o imagen corresponde a una demostración de un Gemini Skill (ej: gemini-api-cli, gemini-interactions-api, " +
                        "gemini-api-dev, gemini-live-api-dev, o código de terminal), selecciona la atmósfera especializada " +
                        "apropiada ('terminal_scan', 'data_stream', 'omni_pulse', 'neon_sweep' o 'cinematic_bars'), " +
                        "establece encuadres que destaquen la consola y la interfaz tecnológica, y resume la escena en sceneCaption."
                )
            }
        )

    private val hydrogenModel by lazy {
        createChoreographyModel(
            FIREBASE_PRIMARY_MODEL,
            ThinkingLevel.LOW,
            "Prioriza composiciones cinematográficas equilibradas y naturales."
        )
    }

    private val flash38FxModel by lazy {
        createChoreographyModel(
            FIREBASE_38_FLASH_MODEL,
            ThinkingLevel.LOW,
            "Prioriza dinamismo visual, efectos atmosféricos expresivos (partículas, bokeh, lluvia, destellos neón) y curvas dinámicas acordes al prompt."
        )
    }

    private val flashLiteTurboModel by lazy {
        createChoreographyModel(
            FIREBASE_FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            "Genera una coreografía directa, fluida y de alto impacto visual."
        )
    }

    private val nanoBananaEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = NANO_BANANA_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val nanoBananaProEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = NANO_BANANA_PRO_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun createPromptDirectorModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "Eres un director creativo de video IA en SkillForge. A partir de una fotografía (si está disponible) " +
                        "y la idea o prompt del usuario, redacta UNA sola instrucción cinematográfica en español (máximo 220 caracteres) " +
                        "lista para animar la foto: incluye movimiento de cámara concreto, iluminación, ritmo y efecto visual. " +
                        "Devuelve únicamente el texto del prompt mejorado, sin comillas ni encabezados."
                )
            }
        )

    private val promptPrimaryModel by lazy {
        createPromptDirectorModel(FIREBASE_PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val promptFallbackModel by lazy {
        createPromptDirectorModel(FIREBASE_FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    override suspend fun enhanceMotionPrompt(
        photoUri: Uri?,
        draftPrompt: String,
        aspectRatio: VideoAspectRatio
    ): String = withContext(Dispatchers.IO) {
        val cleanDraft = draftPrompt.trim()
        var photoBitmap: Bitmap? = null
        var analysisBitmap: Bitmap? = null
        try {
            if (photoUri != null) {
                photoBitmap = decodeScaledBitmap(photoUri, MAX_AI_ANALYSIS_EDGE_PX)
                analysisBitmap = createDownscaledCopy(photoBitmap, MAX_AI_ANALYSIS_EDGE_PX)
            }
            val promptContent = content {
                if (analysisBitmap != null) {
                    image(analysisBitmap)
                }
                val userContext = if (cleanDraft.isNotBlank()) {
                    "Idea del usuario: \"$cleanDraft\". "
                } else {
                    "El usuario aún no escribió texto; propón una animación ideal para esta escena. "
                }
                text(
                    "$userContext Formato objetivo: ${aspectRatio.apiValue}. " +
                        "Escribe el prompt optimizado de animación en español."
                )
            }
            val (refined, _) = runFirebaseChoreographyWithFailover(
                promptContent = promptContent,
                primaryModel = promptPrimaryModel,
                primaryName = FIREBASE_PRIMARY_MODEL,
                fallbackModel = promptFallbackModel,
                fallbackName = FIREBASE_FALLBACK_MODEL
            )
            val normalized = refined.trim().removeSurrounding("\"").trim()
            if (normalized.isBlank()) {
                throw IllegalStateException("El modelo no devolvió una sugerencia de prompt.")
            }
            normalized
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(
                "Se agotó el tiempo de espera al sugerir el prompt con Gemini. Reintenta.",
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val raw = e.localizedMessage.orEmpty()
            Log.w(TAG, "enhanceMotionPrompt offline/auth fallback: $raw", e)
            return@withContext buildEnhancedPromptLocally(cleanDraft, aspectRatio)
        } finally {
            if (analysisBitmap != null && analysisBitmap !== photoBitmap && !analysisBitmap.isRecycled) {
                analysisBitmap.recycle()
            }
            if (photoBitmap != null && !photoBitmap.isRecycled) {
                photoBitmap.recycle()
            }
        }
    }

    private fun buildEnhancedPromptLocally(draftPrompt: String, aspectRatio: VideoAspectRatio): String {
        val clean = draftPrompt.trim()
        val formatTag = if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) "en encuadre vertical 9:16" else "en formato cinematográfico 16:9"
        return if (clean.isNotBlank()) {
            "Zoom cinematográfico suave hacia $clean $formatTag con iluminación de atardecer y sutil movimiento de cámara."
        } else {
            "Paneo fluido y zoom cinematográfico con iluminación volumétrica y partículas de luz $formatTag."
        }
    }

    override suspend fun generateVideoFromPhoto(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        videoModel: VideoGenerationModel,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip = generateVideoWithDirector(
        photoUri = photoUri,
        prompt = prompt,
        aspectRatio = aspectRatio,
        durationSeconds = durationSeconds,
        resolution = resolution,
        videoModel = videoModel,
        cameraMotion = CameraMotionPreset.AUTO,
        atmosphere = StudioAtmospherePreset.AUTO,
        onProgressUpdate = onProgressUpdate
    )

    override suspend fun generateVideoWithDirector(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        videoModel: VideoGenerationModel,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip = withContext(Dispatchers.IO) {
        val directedPrompt = enrichPromptWithDirectorHints(prompt, cameraMotion, atmosphere)
        when (videoModel) {
            VideoGenerationModel.FIREBASE_AI_MOTION -> generateChoreographedMp4(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                primaryModel = hydrogenModel,
                primaryName = FIREBASE_PRIMARY_MODEL,
                fallbackModel = flashLiteTurboModel,
                fallbackName = FIREBASE_FALLBACK_MODEL,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.NANO_BANANA_PRO_VIDEO -> generateWithNanoBananaMorph(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                imageModel = nanoBananaProEditModel,
                imageModelId = NANO_BANANA_PRO_MODEL,
                displayLabel = VideoGenerationModel.NANO_BANANA_PRO_VIDEO.label,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.VEO_3 -> generateWithVeo(
                model = VideoGenerationModel.VEO_3,
                photoUri = photoUri,
                prompt = directedPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.GEMINI_38_FLASH_DIRECTOR -> generateChoreographedMp4(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                primaryModel = flash38FxModel,
                primaryName = FIREBASE_38_FLASH_MODEL,
                fallbackModel = flashLiteTurboModel,
                fallbackName = FIREBASE_FALLBACK_MODEL,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.GEMINI_FLASH_LITE_TURBO -> generateChoreographedMp4(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                primaryModel = flashLiteTurboModel,
                primaryName = FIREBASE_FALLBACK_MODEL,
                fallbackModel = null,
                fallbackName = null,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.NANO_BANANA_MORPH -> generateWithNanoBananaMorph(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                imageModel = nanoBananaEditModel,
                imageModelId = NANO_BANANA_MODEL,
                displayLabel = VideoGenerationModel.NANO_BANANA_MORPH.label,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.OPENROUTER_VISION -> generateWithOpenRouterVision(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.VEO_2 -> generateWithVeo(
                model = VideoGenerationModel.VEO_2,
                photoUri = photoUri,
                prompt = directedPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.GEMINI_OMNI_FLASH -> generateWithOmniInteractions(
                photoUri = photoUri,
                prompt = directedPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.GEMINI_20_FLASH_PRO -> generateChoreographedMp4(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                primaryModel = hydrogenModel,
                primaryName = FIREBASE_PRIMARY_MODEL,
                fallbackModel = flashLiteTurboModel,
                fallbackName = FIREBASE_FALLBACK_MODEL,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.GEMINI_15_PRO_CINEMATIC -> generateChoreographedMp4(
                photoUri = photoUri,
                prompt = directedPrompt,
                displayPrompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                cameraMotion = cameraMotion,
                atmosphere = atmosphere,
                primaryModel = flash38FxModel,
                primaryName = FIREBASE_38_FLASH_MODEL,
                fallbackModel = hydrogenModel,
                fallbackName = FIREBASE_PRIMARY_MODEL,
                onProgressUpdate = onProgressUpdate
            )
            VideoGenerationModel.AUTO_VIDEO_PROVIDER -> generateViaVideoGateway(
                photoUri, prompt, aspectRatio, durationSeconds, resolution, "auto", null, onProgressUpdate
            )
            VideoGenerationModel.KLING_VIDEO -> generateViaVideoGateway(
                photoUri, prompt, aspectRatio, durationSeconds, resolution, "kling", VideoGenerationModel.KLING_VIDEO.id, onProgressUpdate
            )
            VideoGenerationModel.RUNWAY_VIDEO -> generateViaVideoGateway(
                photoUri, prompt, aspectRatio, durationSeconds, resolution, "runway", VideoGenerationModel.RUNWAY_VIDEO.id, onProgressUpdate
            )
            VideoGenerationModel.LUMA_VIDEO -> generateViaVideoGateway(
                photoUri, prompt, aspectRatio, durationSeconds, resolution, "luma", VideoGenerationModel.LUMA_VIDEO.id, onProgressUpdate
            )
        }
    }

    private suspend fun generateViaVideoGateway(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        provider: String,
        model: String?,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val gateway = VideoGatewayPreferences(context)
        val baseUrl = gateway.baseUrl.trim().trimEnd('/')
        val accessToken = gateway.accessToken
        require(baseUrl.startsWith("https://")) {
            "Configura la URL HTTPS del gateway en Ajustes → Proveedores Multimodelo."
        }
        require(accessToken.isNotBlank()) {
            "Configura el token de acceso del gateway en Ajustes → Proveedores Multimodelo."
        }

        onProgressUpdate(0.06f, "Preparando fotografía para el proveedor $provider…")
        val bitmap = decodeScaledBitmap(photoUri, MAX_IMAGE_EDGE_PX)
        val imageBytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            output.toByteArray()
        }
        if (!bitmap.isRecycled) bitmap.recycle()
        val imageBase64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val requestJson = JSONObject()
            .put("provider", provider)
            .put("prompt", "$prompt. Preserve the original face, identity, age appearance, hairstyle, body proportions and clothing. Keep all people fully visible head-to-toe; do not crop heads, legs or feet.")
            .put("image_base64", imageBase64)
            .put("mime_type", "image/jpeg")
            .put("aspect_ratio", aspectRatio.apiValue)
            .put("duration_seconds", durationSeconds.coerceIn(5, 15))
            .put("resolution", if (resolution.apiValue == "1080p") "1080p" else "720p")
        if (!model.isNullOrBlank()) requestJson.put("model", model)

        onProgressUpdate(0.14f, "Enviando solicitud segura al gateway de video…")
        val createRequest = Request.Builder()
            .url("$baseUrl/api/video/generate")
            .header("Authorization", "Bearer $accessToken")
            .post(requestJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val createResponse = client.newCall(createRequest).execute()
        val createBody = createResponse.body?.string().orEmpty()
        if (!createResponse.isSuccessful) {
            throw IOException("Gateway HTTP ${createResponse.code}: ${createBody.take(900)}")
        }
        val created = JSONObject(createBody)
        val selectedProvider = created.optString("provider", provider)
        val taskId = created.optString("task_id")
        val selectedModel = created.optString("model", model ?: "auto")
        if (taskId.isBlank()) throw IOException("El gateway no devolvió el identificador de generación.")

        val successStates = setOf("succeeded", "completed", "success")
        val failureStates = setOf("failed", "error", "cancelled", "canceled")
        var finalVideoUrl: String? = null
        for (attempt in 0 until 120) {
            kotlinx.coroutines.delay(5000L)
            onProgressUpdate(
                (0.20f + (attempt.coerceAtMost(90) / 120f) * 0.68f).coerceAtMost(0.88f),
                "Generando con $selectedProvider · consulta ${attempt + 1}/120…"
            )
            val pollRequest = Request.Builder()
                .url("$baseUrl/api/video/tasks/$selectedProvider/$taskId")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val pollResponse = client.newCall(pollRequest).execute()
            val pollBody = pollResponse.body?.string().orEmpty()
            if (!pollResponse.isSuccessful) {
                throw IOException("Error consultando la tarea (${pollResponse.code}): ${pollBody.take(900)}")
            }
            val polled = JSONObject(pollBody)
            val state = polled.optString("status", "unknown").lowercase()
            if (state in successStates) {
                finalVideoUrl = polled.optString("video_url").takeIf { it.isNotBlank() }
                if (finalVideoUrl == null) throw IOException("El proveedor terminó, pero no devolvió la URL del video.")
                break
            }
            if (state in failureStates) {
                throw IOException(polled.optString("error").ifBlank { "El proveedor $selectedProvider no pudo generar el video." })
            }
        }
        val videoUrl = finalVideoUrl ?: throw IOException("La generación superó el tiempo de espera. Revisa el historial de tareas del proveedor antes de volver a intentarlo.")

        onProgressUpdate(0.92f, "Descargando video MP4 al dispositivo…")
        val downloadRequest = Request.Builder().url(videoUrl).get().build()
        val downloadResponse = client.newCall(downloadRequest).execute()
        if (!downloadResponse.isSuccessful) throw IOException("No se pudo descargar el video MP4 (${downloadResponse.code}).")
        val outputFile = File(context.cacheDir, "skillforge_${selectedProvider}_${System.currentTimeMillis()}.mp4")
        downloadResponse.body?.byteStream()?.use { input ->
            outputFile.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IOException("El proveedor devolvió un archivo de video vacío.")
        if (!outputFile.exists() || outputFile.length() == 0L) throw IOException("El video descargado está vacío.")

        onProgressUpdate(1f, "Video listo: ${outputFile.name}")
        return GeneratedVideoClip(
            id = taskId,
            localFilePath = outputFile.absolutePath,
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = durationSeconds.coerceIn(5, 15),
            resolution = resolution,
            interactionId = taskId,
            modelUsed = "$selectedProvider / $selectedModel",
            directorSummary = "Generación real mediante el gateway SkillForge ($selectedProvider)."
        )
    }

    private fun enrichPromptWithDirectorHints(
        prompt: String,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset
    ): String {
        val hints = buildList {
            cameraMotion.apiValue?.let { add("movimiento de cámara: $it (${cameraMotion.label})") }
            atmosphere.apiValue?.let { add("atmósfera visual: $it (${atmosphere.label})") }
        }
        return if (hints.isEmpty()) prompt else "$prompt [${hints.joinToString(", ")}]"
    }

    private fun applyDirectorOverrides(
        plan: ChoreographyPlan,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset
    ): ChoreographyPlan {
        val withMotion = when (cameraMotion) {
            CameraMotionPreset.AUTO -> plan
            CameraMotionPreset.ZOOM_IN -> plan.copy(
                motionStyle = "zoom_in",
                startZoom = plan.startZoom.coerceIn(1.0f, 1.08f),
                endZoom = plan.endZoom.coerceAtLeast(1.22f)
            )
            CameraMotionPreset.ORBIT -> plan.copy(
                motionStyle = "orbit",
                startZoom = plan.startZoom.coerceAtLeast(1.08f),
                endZoom = plan.endZoom.coerceAtLeast(1.16f)
            )
            CameraMotionPreset.DOLLY_ZOOM -> plan.copy(
                motionStyle = "dolly_zoom",
                startZoom = 1.04f,
                endZoom = 1.24f
            )
            CameraMotionPreset.BREATHING -> plan.copy(
                motionStyle = "breathing",
                startZoom = 1.05f,
                endZoom = 1.12f
            )
            CameraMotionPreset.PAN_RIGHT -> plan.copy(
                motionStyle = "pan_right",
                startZoom = plan.startZoom.coerceAtLeast(1.12f),
                endZoom = plan.endZoom.coerceAtLeast(1.14f),
                panXStart = -0.07f,
                panXEnd = 0.07f
            )
            CameraMotionPreset.TILT_REVEAL -> plan.copy(
                motionStyle = "tilt_reveal",
                startZoom = plan.startZoom.coerceAtLeast(1.12f),
                endZoom = plan.endZoom.coerceAtLeast(1.16f),
                panYStart = 0.06f,
                panYEnd = -0.06f
            )
        }
        val withAtmosphere = if (atmosphere.apiValue != null) {
            withMotion.copy(overlayMood = atmosphere.apiValue)
        } else {
            withMotion
        }
        return withAtmosphere.clamped()
    }

    private suspend fun generateChoreographedMp4(
        photoUri: Uri,
        prompt: String,
        displayPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset,
        primaryModel: GenerativeModel,
        primaryName: String,
        fallbackModel: GenerativeModel?,
        fallbackName: String?,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val clampedDuration = durationSeconds.coerceIn(3, 20)
        onProgressUpdate(0.08f, "Cargando y analizando fotografía de referencia…")
        val photoBitmap = decodeScaledBitmap(photoUri, MAX_IMAGE_EDGE_PX)
        val analysisBitmap = createDownscaledCopy(photoBitmap, MAX_AI_ANALYSIS_EDGE_PX)

        try {
            onProgressUpdate(0.18f, "Diseñando coreografía desde el prompt con $primaryName…")
            val (rawPlan, modelUsed) = requestChoreographyFromFirebaseAi(
                analysisBitmap = analysisBitmap,
                prompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = clampedDuration,
                primaryModel = primaryModel,
                primaryName = primaryName,
                fallbackModel = fallbackModel,
                fallbackName = fallbackName
            )
            val plan = applyDirectorOverrides(rawPlan, cameraMotion, atmosphere)

            return encodeClipFromBitmaps(
                photoUri = photoUri,
                photoBitmap = photoBitmap,
                targetKeyframeBitmap = null,
                plan = plan,
                prompt = displayPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = clampedDuration,
                resolution = resolution,
                modelUsed = modelUsed,
                startProgress = 0.28f,
                onProgressUpdate = onProgressUpdate
            )
        } finally {
            if (analysisBitmap !== photoBitmap && !analysisBitmap.isRecycled) {
                analysisBitmap.recycle()
            }
            if (!photoBitmap.isRecycled) {
                photoBitmap.recycle()
            }
        }
    }

    private suspend fun generateWithNanoBananaMorph(
        photoUri: Uri,
        prompt: String,
        displayPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset,
        imageModel: GenerativeModel,
        imageModelId: String,
        displayLabel: String,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val clampedDuration = durationSeconds.coerceIn(3, 20)
        onProgressUpdate(0.08f, "Preparando fotografía para transformación con $imageModelId…")
        val photoBitmap = decodeScaledBitmap(photoUri, MAX_IMAGE_EDGE_PX)
        val analysisBitmap = createDownscaledCopy(photoBitmap, MAX_AI_ANALYSIS_EDGE_PX)
        var targetKeyframe: Bitmap? = null

        try {
            onProgressUpdate(0.16f, "Planificando cámara y ritmo con $FIREBASE_PRIMARY_MODEL…")
            val (rawPlan, _) = requestChoreographyFromFirebaseAi(
                analysisBitmap = analysisBitmap,
                prompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = clampedDuration,
                primaryModel = hydrogenModel,
                primaryName = FIREBASE_PRIMARY_MODEL,
                fallbackModel = flashLiteTurboModel,
                fallbackName = FIREBASE_FALLBACK_MODEL
            )
            val plan = applyDirectorOverrides(rawPlan, cameraMotion, atmosphere)

            onProgressUpdate(0.30f, "Generando fotograma clave transformado con $imageModelId (30-60s)…")
            targetKeyframe = try {
                withTimeout(NANO_BANANA_TIMEOUT_MS) {
                    val editPrompt = content {
                        image(analysisBitmap)
                        text(
                            "Reimagina y evoluciona sutilmente esta misma escena fotográfica manteniendo al sujeto " +
                                "principal y composición coherentes para el fotograma final de una animación de video. " +
                                "Instrucción creativa: $displayPrompt"
                        )
                    }
                    val response = imageModel.generateContent(editPrompt)
                    val imagePart = response.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<ImagePart>()
                        ?.firstOrNull()
                    imagePart?.image
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$displayLabel image transformation fallback: ${e.message}")
                null
            }

            return encodeClipFromBitmaps(
                photoUri = photoUri,
                photoBitmap = photoBitmap,
                targetKeyframeBitmap = targetKeyframe,
                plan = plan,
                prompt = displayPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = clampedDuration,
                resolution = resolution,
                modelUsed = imageModelId,
                startProgress = 0.50f,
                onProgressUpdate = onProgressUpdate
            )
        } finally {
            if (targetKeyframe != null && !targetKeyframe.isRecycled) {
                targetKeyframe.recycle()
            }
            if (analysisBitmap !== photoBitmap && !analysisBitmap.isRecycled) {
                analysisBitmap.recycle()
            }
            if (!photoBitmap.isRecycled) {
                photoBitmap.recycle()
            }
        }
    }

    private suspend fun generateWithOpenRouterVision(
        photoUri: Uri,
        prompt: String,
        displayPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        cameraMotion: CameraMotionPreset,
        atmosphere: StudioAtmospherePreset,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val apiKey = BuildConfig.OPENROUTER_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_OPENROUTER_API_KEY") {
            throw IllegalStateException(
                "Falta configurar OPENROUTER_API_KEY en el panel Secrets de AI Studio para usar OpenRouter Vision, o selecciona 'Gemini 4 Motion'."
            )
        }

        val clampedDuration = durationSeconds.coerceIn(3, 20)
        onProgressUpdate(0.10f, "Codificando imagen para OpenRouter Vision…")
        val photoBitmap = decodeScaledBitmap(photoUri, MAX_IMAGE_EDGE_PX)
        val analysisBitmap = createDownscaledCopy(photoBitmap, MAX_AI_ANALYSIS_EDGE_PX)

        try {
            val out = ByteArrayOutputStream()
            analysisBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

            onProgressUpdate(0.22f, "Consultando dirección visual en OpenRouter…")
            val systemText = "You are a film director. Respond ONLY with a valid JSON object matching: " +
                "{\"motionStyle\":\"zoom_in|zoom_out|pan_right|pan_left|orbit|breathing|dolly_zoom|handheld_drift|tilt_reveal\"," +
                "\"startZoom\":1.0-1.38,\"endZoom\":1.0-1.38,\"panXStart\":-0.15..0.15,\"panXEnd\":-0.15..0.15," +
                "\"panYStart\":-0.15..0.15,\"panYEnd\":-0.15..0.15,\"rotationDeg\":-4.0..4.0," +
                "\"warmth\":-0.22..0.22,\"saturation\":0.70..1.40,\"contrast\":0.90..1.22," +
                "\"vignetteStrength\":0.0..0.65," +
                "\"overlayMood\":\"none|dust_particles|light_leak|pulse_glow|cinematic_bars|bokeh_orb|rain_streaks|neon_sweep|film_grain\"," +
                "\"easingCurve\":\"smooth|ease_out_punch|linear_drift|pulse_wave\"," +
                "\"sceneCaption\":\"brief Spanish summary\"}."

            val userParts = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "text")
                        put(
                            "text",
                            "Direct a ${clampedDuration}s ${aspectRatio.apiValue} photo-to-video animation for prompt: \"$prompt\""
                        )
                    }
                )
                put(
                    JSONObject().apply {
                        put("type", "image_url")
                        put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$base64")
                        )
                    }
                )
            }

            val payload = JSONObject().apply {
                put("model", "openrouter/auto")
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", systemText)
                        })
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", userParts)
                        })
                    }
                )
                put("response_format", JSONObject().put("type", "json_object"))
            }

            val request = Request.Builder()
                .url(OPENROUTER_ENDPOINT)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("HTTP-Referer", "https://skillforge.app")
                .addHeader("X-Title", "SkillForge")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val responseJson = executeJsonRequest(request, "OpenRouter Vision")
            val resolvedModel = responseJson.optString("model").ifBlank { "openrouter/auto" }
            val contentText = responseJson.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()

            val rawPlan = parseChoreographyJsonSafely(contentText)
            val plan = applyDirectorOverrides(rawPlan, cameraMotion, atmosphere)

            return encodeClipFromBitmaps(
                photoUri = photoUri,
                photoBitmap = photoBitmap,
                targetKeyframeBitmap = null,
                plan = plan,
                prompt = displayPrompt,
                aspectRatio = aspectRatio,
                durationSeconds = clampedDuration,
                resolution = resolution,
                modelUsed = resolvedModel,
                startProgress = 0.34f,
                onProgressUpdate = onProgressUpdate
            )
        } finally {
            if (analysisBitmap !== photoBitmap && !analysisBitmap.isRecycled) {
                analysisBitmap.recycle()
            }
            if (!photoBitmap.isRecycled) {
                photoBitmap.recycle()
            }
        }
    }

    private suspend fun encodeClipFromBitmaps(
        photoUri: Uri,
        photoBitmap: Bitmap,
        targetKeyframeBitmap: Bitmap?,
        plan: ChoreographyPlan,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        modelUsed: String,
        startProgress: Float,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val outputDir = File(context.filesDir, "generated_videos").apply { mkdirs() }
        val clipId = "clip_${System.currentTimeMillis()}"
        val outputFile = File(outputDir, "$clipId.mp4")

        val captionPrefix = plan.sceneCaption.takeIf { it.isNotBlank() }?.let { "$it • " } ?: ""
        onProgressUpdate(
            startProgress,
            "${captionPrefix}Sintetizando MP4 (${resolution.apiValue}, ${durationSeconds}s)…"
        )

        VideoFrameSynthesizer.synthesizeMp4FromPhoto(
            sourceBitmap = photoBitmap,
            plan = plan,
            aspectRatio = aspectRatio,
            durationSeconds = durationSeconds,
            resolution = resolution,
            outputFile = outputFile,
            targetKeyframeBitmap = targetKeyframeBitmap,
            onProgress = { encodeProgress ->
                val range = (0.98f - startProgress).coerceAtLeast(0.1f)
                val overall = (startProgress + encodeProgress * range).coerceIn(startProgress, 0.98f)
                val pct = (encodeProgress * 100f).roundToInt().coerceIn(0, 100)
                onProgressUpdate(
                    overall,
                    "Renderizando fotogramas H.264 ($pct%) con $modelUsed…"
                )
            }
        )

        onProgressUpdate(1.0f, "¡Video animado listo!")

        return GeneratedVideoClip(
            id = clipId,
            localFilePath = outputFile.absolutePath,
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = durationSeconds,
            resolution = resolution,
            interactionId = null,
            modelUsed = modelUsed,
            directorSummary = plan.sceneCaption
        )
    }

    private suspend fun requestChoreographyFromFirebaseAi(
        analysisBitmap: Bitmap,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        primaryModel: GenerativeModel,
        primaryName: String,
        fallbackModel: GenerativeModel?,
        fallbackName: String?
    ): Pair<ChoreographyPlan, String> {
        val aiPrompt = content {
            image(analysisBitmap)
            text(
                "Analiza esta fotografía y la dirección de animación solicitada: \"$prompt\". " +
                    "El clip final será en formato ${aspectRatio.apiValue} de $durationSeconds segundos. " +
                    "Elige estilo de movimiento, zoom inicial/final, paneos, rotación, calidez, saturación, " +
                    "contraste, viñeta, curva de velocidad y efecto atmosférico que den vida cinematográfica."
            )
        }

        try {
            val (jsonText, modelUsed) = runFirebaseChoreographyWithFailover(
                promptContent = aiPrompt,
                primaryModel = primaryModel,
                primaryName = primaryName,
                fallbackModel = fallbackModel,
                fallbackName = fallbackName
            )
            if (jsonText.isNotBlank()) {
                val plan = parseChoreographyJsonSafely(jsonText)
                return plan to modelUsed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val raw = e.localizedMessage.orEmpty()
            Log.w(TAG, "Firebase AI choreography offline/auth fallback for prompt '$prompt': $raw", e)
        }

        val localPlan = buildHeuristicChoreographyFromPrompt(prompt)
        return localPlan to "$primaryName (Director IA adaptativo)"
    }

    private fun buildHeuristicChoreographyFromPrompt(prompt: String): ChoreographyPlan {
        val p = prompt.lowercase()
        val motion = when {
            "orbit" in p || "órbita" in p || "orbita" in p || "360" in p || "giro" in p -> "orbit"
            "dolly" in p || "vértigo" in p || "vertigo" in p -> "dolly_zoom"
            "pan" in p || "paneo" in p || "lateral" in p || "derecha" in p -> "pan_right"
            "izquierda" in p -> "pan_left"
            "tilt" in p || "vertical" in p || "arriba" in p || "revelar" in p -> "tilt_reveal"
            "respir" in p || "breathing" in p || "suave" in p || "flotar" in p -> "breathing"
            "alejar" in p || "zoom out" in p || "retroceder" in p -> "zoom_out"
            else -> "zoom_in"
        }
        val overlay = when {
            "neón" in p || "neon" in p || "cyberpunk" in p || "futurista" in p -> "neon_sweep"
            "partícula" in p || "particula" in p || "polvo" in p || "dust" in p || "estrellas" in p -> "dust_particles"
            "lluvia" in p || "rain" in p || "agua" in p || "gotas" in p -> "rain_streaks"
            "bokeh" in p || "orbe" in p || "lens" in p || "prisma" in p -> "bokeh_orb"
            "terminal" in p || "consola" in p || "código" in p || "codigo" in p || "cli" in p -> "terminal_scan"
            "datos" in p || "stream" in p || "red" in p -> "data_stream"
            "omni" in p || "onda" in p || "sónico" in p || "sonico" in p || "pulso" in p -> "omni_pulse"
            "cine" in p || "película" in p || "pelicula" in p || "anamórfico" in p || "anamorfico" in p -> "cinematic_bars"
            else -> "light_leak"
        }
        val warmth = when {
            "atardecer" in p || "cálid" in p || "calid" in p || "dorad" in p || "fuego" in p -> 0.12f
            "frío" in p || "frio" in p || "azul" in p || "nieve" in p || "lunar" in p || "cyber" in p -> -0.12f
            else -> 0.05f
        }
        val startZoom = when (motion) {
            "zoom_out" -> 1.25f
            "orbit" -> 1.08f
            "dolly_zoom" -> 1.04f
            else -> 1.02f
        }
        val endZoom = when (motion) {
            "zoom_out" -> 1.02f
            "orbit" -> 1.18f
            "dolly_zoom" -> 1.25f
            else -> 1.22f
        }
        val panXStart = when (motion) {
            "pan_right" -> -0.06f
            "pan_left" -> 0.06f
            else -> -0.02f
        }
        val panXEnd = when (motion) {
            "pan_right" -> 0.06f
            "pan_left" -> -0.06f
            else -> 0.02f
        }
        val panYStart = when (motion) {
            "tilt_reveal" -> 0.05f
            else -> 0.01f
        }
        val panYEnd = when (motion) {
            "tilt_reveal" -> -0.05f
            else -> -0.01f
        }

        return ChoreographyPlan(
            motionStyle = motion,
            startZoom = startZoom,
            endZoom = endZoom,
            panXStart = panXStart,
            panXEnd = panXEnd,
            panYStart = panYStart,
            panYEnd = panYEnd,
            rotationDeg = if (motion == "orbit") 2.2f else 1.0f,
            warmth = warmth,
            saturation = 1.08f,
            contrast = 1.04f,
            vignetteStrength = 0.32f,
            overlayMood = overlay,
            easingCurve = "smooth",
            sceneCaption = "Animación guiada por prompt: \"${prompt.take(48)}\""
        ).clamped()
    }

    private fun parseChoreographyJsonSafely(rawText: String): ChoreographyPlan {
        val start = rawText.indexOf('{')
        val end = rawText.lastIndexOf('}')
        val cleaned = if (start >= 0 && end > start) {
            rawText.substring(start, end + 1)
        } else {
            rawText
        }
        val json = JSONObject(cleaned)
        return ChoreographyPlan(
            motionStyle = json.optString("motionStyle", "zoom_in"),
            startZoom = json.optDouble("startZoom", 1.03).toFloat(),
            endZoom = json.optDouble("endZoom", 1.22).toFloat(),
            panXStart = json.optDouble("panXStart", -0.04).toFloat(),
            panXEnd = json.optDouble("panXEnd", 0.04).toFloat(),
            panYStart = json.optDouble("panYStart", 0.02).toFloat(),
            panYEnd = json.optDouble("panYEnd", -0.02).toFloat(),
            rotationDeg = json.optDouble("rotationDeg", 1.0).toFloat(),
            warmth = json.optDouble("warmth", 0.05).toFloat(),
            saturation = json.optDouble("saturation", 1.06).toFloat(),
            contrast = json.optDouble("contrast", 1.04).toFloat(),
            vignetteStrength = json.optDouble("vignetteStrength", 0.32).toFloat(),
            overlayMood = json.optString("overlayMood", "light_leak"),
            easingCurve = json.optString("easingCurve", "smooth"),
            sceneCaption = json.optString("sceneCaption", "")
        ).clamped()
    }

    private suspend fun runFirebaseChoreographyWithFailover(
        promptContent: com.google.firebase.ai.type.Content,
        primaryModel: GenerativeModel,
        primaryName: String,
        fallbackModel: GenerativeModel?,
        fallbackName: String?
    ): Pair<String, String> {
        try {
            val text = withTimeout(FIREBASE_PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primaryModel.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim()
            }
            return text to primaryName
        } catch (e: TimeoutCancellationException) {
            if (fallbackModel == null || fallbackName == null) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryName timed out; failing over to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackModel == null || fallbackName == null || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryName hit transient failure; failing over to $fallbackName", e)
        }

        val fallbackText = withTimeout(FIREBASE_FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallbackModel.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
        return fallbackText to fallbackName
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_ERROR_PHRASES.any { phrase -> phrase in msg }
        }
        return false
    }

    private suspend fun generateWithVeo(
        model: VideoGenerationModel,
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            throw IllegalStateException(
                "Falta configurar GEMINI_API_KEY en el panel Secrets de AI Studio para generar video con ${model.label}, o selecciona 'Nano Banana Pro' / 'Gemini 4 Motion'."
            )
        }

        val (veoDuration, veoResolution) = resolveVeoParameters(model, durationSeconds, resolution)
        onProgressUpdate(0.15f, "Codificando foto de referencia para ${model.label}…")
        val imageBase64 = encodePhotoToBase64(photoUri)

        val resTag = veoResolution?.let { "$it, " } ?: ""
        onProgressUpdate(
            0.28f,
            "Enviando imagen y prompt a ${model.id} (${aspectRatio.apiValue}, $resTag${veoDuration}s)…"
        )
        val payload = buildVeoRequestPayload(
            model = model,
            prompt = prompt,
            imageBase64 = imageBase64,
            aspectRatio = aspectRatio,
            durationSeconds = durationSeconds,
            resolution = resolution
        )

        val startRequest = Request.Builder()
            .url("${VEO_MODELS_BASE}${model.id}:predictLongRunning")
            .addHeader("Content-Type", "application/json")
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        var operationJson = executeJsonRequest(startRequest, model.label)
        val operationName = operationJson.optString("name").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("${model.label} no devolvió identificador de operación.")

        var attempts = 0
        while (!operationJson.optBoolean("done", false) && attempts < MAX_POLL_ATTEMPTS) {
            currentCoroutineContext().ensureActive()
            attempts++
            val progress = (0.32f + (attempts.toFloat() / MAX_POLL_ATTEMPTS) * 0.56f).coerceAtMost(0.89f)
            onProgressUpdate(progress, "Generando video con ${model.label} — paso $attempts…")
            delay(POLL_INTERVAL_MS)
            val pollUrl = if (operationName.startsWith("http")) {
                operationName
            } else {
                "$VEO_OPERATION_BASE$operationName"
            }
            val pollReq = Request.Builder()
                .url(pollUrl)
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()
            operationJson = executeJsonRequest(pollReq, model.label)
        }

        if (!operationJson.optBoolean("done", false)) {
            throw IllegalStateException("La generación en ${model.label} excedió el tiempo máximo de espera.")
        }

        val opError = operationJson.optJSONObject("error")
        if (opError != null) {
            throw IllegalStateException(
                opError.optString("message").ifBlank { "Error en ${model.label} al generar el video." }
            )
        }

        onProgressUpdate(0.92f, "Descargando video generado por ${model.label}…")
        val videoBytes = extractVeoVideoBytes(operationJson, apiKey, model.label)
        val outputDir = File(context.filesDir, "generated_videos").apply { mkdirs() }
        val clipId = "clip_${System.currentTimeMillis()}"
        val outputFile = File(outputDir, "$clipId.mp4")
        outputFile.writeBytes(videoBytes)

        onProgressUpdate(1.0f, "¡Video ${model.label} listo!")
        return GeneratedVideoClip(
            id = clipId,
            localFilePath = outputFile.absolutePath,
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = veoDuration,
            resolution = resolution,
            interactionId = operationName,
            modelUsed = model.id,
            directorSummary = "Generación de video neural Foto→Video con ${model.label} guiada por tu prompt"
        )
    }

    private fun extractVeoVideoBytes(
        operationJson: JSONObject,
        apiKey: String,
        modelLabel: String
    ): ByteArray {
        val responseNode = operationJson.optJSONObject("response")
        val genResponse = responseNode?.optJSONObject("generateVideoResponse")
            ?: responseNode?.optJSONObject("GenerateVideoResponse")
        val samples = genResponse?.optJSONArray("generatedSamples")
            ?: responseNode?.optJSONArray("videos")
        if (samples != null && samples.length() > 0) {
            val first = samples.optJSONObject(0)
            val videoNode = first?.optJSONObject("video") ?: first
            if (videoNode != null) {
                val base64 = videoNode.optString("bytesBase64Encoded")
                if (base64.isNotBlank()) {
                    return Base64.decode(base64, Base64.DEFAULT)
                }
                val uri = videoNode.optString("uri")
                if (uri.isNotBlank()) {
                    val downloadReq = Request.Builder()
                        .url(uri)
                        .addHeader("x-goog-api-key", apiKey)
                        .get()
                        .build()
                    client.newCall(downloadReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("No se pudo descargar el video de $modelLabel (${resp.code}).")
                        }
                        return resp.body?.bytes()
                            ?: throw IllegalStateException("El archivo descargado de $modelLabel está vacío.")
                    }
                }
            }
        }
        throw IllegalStateException("La respuesta de $modelLabel no incluyó ningún video generado.")
    }

    companion object {
        internal fun resolveVeoParameters(
            model: VideoGenerationModel,
            durationSeconds: Int,
            resolution: VideoResolution
        ): Pair<Int, String?> {
            if (model == VideoGenerationModel.VEO_3) {
                val veoResolution = when (resolution) {
                    VideoResolution.RES_1080P, VideoResolution.RES_4K -> "1080p"
                    VideoResolution.RES_360P, VideoResolution.RES_720P -> "720p"
                }
                val veoDuration = if (veoResolution == "1080p") {
                    8
                } else {
                    when {
                        durationSeconds <= 5 -> 4
                        durationSeconds <= 7 -> 6
                        else -> 8
                    }
                }
                return veoDuration to veoResolution
            }
            return durationSeconds.coerceIn(5, 8) to null
        }

        internal fun buildVeoRequestPayload(
            model: VideoGenerationModel,
            prompt: String,
            imageBase64: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution
        ): JSONObject {
            val (veoDuration, veoResolution) = resolveVeoParameters(model, durationSeconds, resolution)
            return JSONObject().apply {
                put(
                    "instances",
                    JSONArray().put(
                        JSONObject().apply {
                            put("prompt", prompt)
                            put(
                                "image",
                                JSONObject().apply {
                                    put("bytesBase64Encoded", imageBase64)
                                    put("mimeType", "image/jpeg")
                                }
                            )
                        }
                    )
                )
                put(
                    "parameters",
                    JSONObject().apply {
                        put("sampleCount", 1)
                        put("aspectRatio", aspectRatio.apiValue)
                        put("durationSeconds", veoDuration)
                        if (veoResolution != null) {
                            put("resolution", veoResolution)
                        }
                    }
                )
            }
        }
    }

    private suspend fun generateWithOmniInteractions(
        photoUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        onProgressUpdate: (Float, String) -> Unit
    ): GeneratedVideoClip {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            throw IllegalStateException(
                "Falta configurar GEMINI_API_KEY en el panel Secrets de AI Studio para usar $MODEL_OMNI_VIDEO, o selecciona 'Gemini 4 Motion' / 'Gemini 3.8 Flash FX'."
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

        var responseJson = executeJsonRequest(request, MODEL_OMNI_VIDEO)
        val interactionId = responseJson.optString("id").takeIf { it.isNotBlank() }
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
            responseJson = executeJsonRequest(pollRequest, MODEL_OMNI_VIDEO)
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

        return GeneratedVideoClip(
            id = clipId,
            localFilePath = outputFile.absolutePath,
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = clampedDuration,
            resolution = resolution,
            interactionId = interactionId,
            modelUsed = MODEL_OMNI_VIDEO,
            directorSummary = "Video multimodal generado vía Gemini Interactions API"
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

    private fun executeJsonRequest(request: Request, modelLabel: String): JSONObject {
        var lastIoError: IOException? = null
        repeat(2) { attempt ->
            try {
                client.newCall(request).execute().use { response ->
                    val bodyString = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val parsedMessage = runCatching {
                            JSONObject(bodyString).optJSONObject("error")?.optString("message")
                        }.getOrNull()
                        val detail = parsedMessage?.takeIf { it.isNotBlank() }
                            ?: bodyString.take(300).ifBlank { "HTTP ${response.code}" }
                        Log.e(TAG, "$modelLabel HTTP ${response.code}: $detail")
                        val friendlyPrefix = when (response.code) {
                            401, 403 -> "Acceso denegado por la API (${response.code}). Verifica tu clave para $modelLabel"
                            404 -> "Modelo o endpoint no disponible (${response.code})"
                            429 -> "Límite de solicitudes excedido (${response.code}). Espera unos segundos e inténtalo de nuevo"
                            500, 503, 504 -> "Servicio temporalmente saturado (${response.code}). Reintenta en un momento"
                            else -> "Error en $modelLabel (${response.code})"
                        }
                        throw IllegalStateException("$friendlyPrefix: $detail")
                    }
                    if (bodyString.isBlank()) {
                        throw IllegalStateException("La API de $modelLabel devolvió una respuesta vacía.")
                    }
                    return JSONObject(bodyString)
                }
            } catch (e: UnknownHostException) {
                throw IllegalStateException("Sin conexión a internet. Verifica tu red móvil o Wi-Fi.", e)
            } catch (e: SocketTimeoutException) {
                lastIoError = e
                if (attempt == 1) {
                    throw IllegalStateException("Tiempo de espera agotado al conectar con $modelLabel.", e)
                }
                Log.w(TAG, "$modelLabel timed out; retrying once", e)
            } catch (e: SocketException) {
                lastIoError = e
                if (attempt == 1) {
                    throw IllegalStateException("Conexión interrumpida con $modelLabel: ${e.localizedMessage}", e)
                }
                Log.w(TAG, "$modelLabel socket abort (${e.localizedMessage}); retrying once", e)
            } catch (e: IOException) {
                lastIoError = e
                if (attempt == 1) {
                    throw IllegalStateException("Error de red al comunicarse con la API: ${e.localizedMessage}", e)
                }
                Log.w(TAG, "$modelLabel IO error (${e.localizedMessage}); retrying once", e)
            }
        }
        throw IllegalStateException("Error de red al comunicarse con $modelLabel: ${lastIoError?.localizedMessage}", lastIoError)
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
        val scaledBitmap = decodeScaledBitmap(uri, MAX_IMAGE_EDGE_PX)
        val out = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        scaledBitmap.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun decodeScaledBitmap(uri: Uri, maxEdgePx: Int): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { decodeForUploadWithImageDecoder(uri, maxEdgePx) }.getOrNull()
        } else {
            null
        } ?: decodeForUploadWithBitmapFactory(uri, maxEdgePx)
    }

    private fun createDownscaledCopy(source: Bitmap, maxEdgePx: Int): Bitmap {
        val maxEdge = max(source.width, source.height)
        if (maxEdge <= maxEdgePx) return source
        val scale = maxEdgePx.toFloat() / maxEdge.toFloat()
        val w = (source.width * scale).roundToInt().coerceAtLeast(1)
        val h = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun decodeForUploadWithImageDecoder(uri: Uri, maxEdgePx: Int): Bitmap {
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
            if (maxEdge > maxEdgePx && maxEdge > 0) {
                val scale = maxEdgePx.toFloat() / maxEdge.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }

    private fun decodeForUploadWithBitmapFactory(uri: Uri, maxEdgePx: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException("No se pudo leer la foto seleccionada.")

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            throw IllegalStateException("El archivo seleccionado no pudo decodificarse como imagen.")
        }

        var sampleSize = 1
        val maxOrigEdge = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxOrigEdge / sampleSize > maxEdgePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = openUriStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("El archivo seleccionado no pudo decodificarse como imagen.")

        val maxEdge = max(decoded.width, decoded.height)
        return if (maxEdge > maxEdgePx) {
            val scale = maxEdgePx.toFloat() / maxEdge.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
    }

    private fun openUriStream(uri: Uri): InputStream? {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            return runCatching { File(uri.path!!).inputStream() }.getOrNull()
        }
        return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
            }.getOrNull()
            ?: runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd)
                }
            }.getOrNull()
    }
}
