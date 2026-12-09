package com.example.data

import com.example.model.GeminiSkillInfo

object SkillCatalog {
    val skills: List<GeminiSkillInfo> = listOf(
        GeminiSkillInfo(
            id = "gemini-api-cli",
            title = "gemini-api-cli",
            badge = "CLI y Scripts",
            summary = "Habilidad de línea de comandos sin dependencias para generar multimedia, analizar PDF/URLs, transcribir audio y ejecutar Deep Research desde la terminal.",
            installCommand = "npx skills add google-gemini/gemini-skills --skill gemini-api-cli",
            sampleCliCommand = "gemini-api generate --model gemini-4-hydrogen --prompt \"Resume las notas de versión\"",
            highlights = listOf(
                "Guarda salidas multimedia directo en disco",
                "Soporta banderas --jq y --body para automatización",
                "Analiza PDF, enlaces de YouTube y subtítulos SRT"
            )
        ),
        GeminiSkillInfo(
            id = "gemini-interactions-api",
            title = "gemini-interactions-api",
            badge = "Video y Audio Omni",
            summary = "Impulsa interacciones conversacionales con gemini-omni-1.2-flash para animar fotos a video en 16:9/9:16, múltiples resoluciones y audio sincronizado.",
            installCommand = "npx skills add google-gemini/gemini-skills --skill gemini-interactions-api",
            sampleCliCommand = "POST /v1beta/interactions  { model: \"gemini-omni-1.2-flash\", aspect_ratio: \"16:9\" }",
            highlights = listOf(
                "Soporta video horizontal 16:9 y vertical 9:16",
                "Anima a partir de fotos de referencia",
                "Edición continua con previous_interaction_id"
            )
        ),
        GeminiSkillInfo(
            id = "gemini-api-dev",
            title = "gemini-api-dev",
            badge = "SDK Principal",
            summary = "Buenas prácticas para integrar la API de Gemini con Búsqueda de Google, esquemas JSON estrictos y respuestas en streaming.",
            installCommand = "npx skills add google-gemini/gemini-skills --skill gemini-api-dev",
            sampleCliCommand = "Firebase.ai.generativeModel(\"gemini-4-hydrogen\", tools = listOf(Tool.googleSearch()))",
            highlights = listOf(
                "Fundamentación con Búsqueda de Google y citas",
                "Esquemas JSON estrictos con responseSchema",
                "Patrones automáticos de respaldo entre modelos"
            )
        ),
        GeminiSkillInfo(
            id = "gemini-live-api-dev",
            title = "gemini-live-api-dev",
            badge = "Tiempo Real",
            summary = "Patrones de transmisión WebSocket bidireccional de baja latencia para voz en vivo, cámara y agentes conversacionales.",
            installCommand = "npx skills add google-gemini/gemini-skills --skill gemini-live-api-dev",
            sampleCliCommand = "wss://generativelanguage.googleapis.com/ws/...BidiGenerateContent",
            highlights = listOf(
                "Streaming bidireccional de audio y video",
                "Detección de voz e interrupción natural",
                "Síntesis de audio nativo en tiempo real"
            )
        )
    )

    val quickSearchQueries: List<String> = listOf(
        "¿Qué instala npx skills add google-gemini/gemini-skills --skill gemini-api-cli y cómo se usa?",
        "¿Cuáles son los parámetros de gemini-omni-1.2-flash en la API Interactions para generar video?",
        "¿Cómo funciona Google Search Grounding en Gemini con gemini-4-hydrogen?",
        "Muestra comandos prácticos de gemini-api-cli para generar multimedia y transcribir"
    )

    val motionPresets: List<String> = listOf(
        "Zoom cinematográfico lento hacia el sujeto con luz cálida de atardecer",
        "Efecto vértigo dolly-zoom suave con partículas flotantes doradas",
        "Ambiente nocturno cyberpunk con reflejos neón y lluvia ligera en movimiento",
        "Órbita de estudio 360° con bokeh luminoso y barras de cine anamórficas",
        "Paneo lateral fluido con brisa de hora dorada y contraste cinematográfico",
        "Transformar la iluminación en escena mágica brillante con resplandor suave"
    )

    val skillDemoPresets: List<SkillDemoPreset> = listOf(
        SkillDemoPreset(
            skillId = "gemini-api-cli",
            title = "CLI Runner",
            badge = "Terminal • CLI",
            category = "Automatización Terminal",
            prompt = "Demostración técnica interactiva de terminal con gemini-api-cli ejecutando comandos multimedia, escaneo de logs con tipografía monospace, resplandor verde fósforo y paneo dinámico sobre la consola.",
            recommendedModel = com.example.model.VideoGenerationModel.FIREBASE_AI_MOTION,
            recommendedAspectRatio = com.example.model.VideoAspectRatio.LANDSCAPE_16_9,
            overlayMood = "terminal_scan"
        ),
        SkillDemoPreset(
            skillId = "gemini-interactions-api",
            title = "Omni Video",
            badge = "Omni 1.2 • Video",
            category = "Video y Audio Multimodal",
            prompt = "Demostración de gemini-interactions-api y gemini-omni-1.2-flash animando un fotograma estático hacia video cinematográfico fluido con ondas neón púrpura y zoom continuo.",
            recommendedModel = com.example.model.VideoGenerationModel.GEMINI_38_FLASH_DIRECTOR,
            recommendedAspectRatio = com.example.model.VideoAspectRatio.LANDSCAPE_16_9,
            overlayMood = "omni_pulse"
        ),
        SkillDemoPreset(
            skillId = "gemini-api-dev",
            title = "Search Grounding",
            badge = "SDK • Live Data",
            category = "Google Search Grounding",
            prompt = "Demostración de gemini-api-dev con Google Search Grounding mostrando fuentes web animadas flotando sobre la escena, chips de citas verificadas y pulso de datos en tiempo real.",
            recommendedModel = com.example.model.VideoGenerationModel.FIREBASE_AI_MOTION,
            recommendedAspectRatio = com.example.model.VideoAspectRatio.LANDSCAPE_16_9,
            overlayMood = "data_stream"
        ),
        SkillDemoPreset(
            skillId = "gemini-live-api-dev",
            title = "Live Stream",
            badge = "WebSocket • Realtime",
            category = "Audio y Voz Bidireccional",
            prompt = "Demostración de gemini-live-api-dev con onda de audio estéreo reactiva en tiempo real, streaming WebSocket de baja latencia con partículas sónicas y destellos cian.",
            recommendedModel = com.example.model.VideoGenerationModel.GEMINI_38_FLASH_DIRECTOR,
            recommendedAspectRatio = com.example.model.VideoAspectRatio.LANDSCAPE_16_9,
            overlayMood = "pulse_glow"
        )
    )
}

data class SkillDemoPreset(
    val skillId: String,
    val title: String,
    val badge: String,
    val category: String,
    val prompt: String,
    val recommendedModel: com.example.model.VideoGenerationModel,
    val recommendedAspectRatio: com.example.model.VideoAspectRatio,
    val overlayMood: String
)
