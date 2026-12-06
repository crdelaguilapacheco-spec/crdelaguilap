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
        "Movimiento suave de cámara hacia adelante con atmósfera cinematográfica",
        "Efecto paralaje sutil, brisa ligera y luz cálida de hora dorada",
        "Órbita dinámica de estudio con iluminación de borde nítida y movimiento natural",
        "Pulso neón cyberpunk vibrante con desplazamiento suave de cámara y reflejos"
    )
}
