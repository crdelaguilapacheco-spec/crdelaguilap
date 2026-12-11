import { GeminiSkillInfo, VideoModelOption } from '../types';

export const SKILL_CATALOG: GeminiSkillInfo[] = [
  {
    id: 'gemini-api-cli',
    title: 'gemini-api-cli',
    badge: 'CLI y Scripts',
    summary: 'Habilidad de línea de comandos sin dependencias para generar multimedia, analizar PDF/URLs, transcribir audio y ejecutar Deep Research desde la terminal.',
    installCommand: 'npx skills add google-gemini/gemini-skills --skill gemini-api-cli',
    sampleCliCommand: 'gemini-api generate --model gemini-4-hydrogen --prompt "Resume las notas de versión"',
    highlights: [
      'Guarda salidas multimedia directo en disco',
      'Soporta banderas --jq y --body para automatización',
      'Analiza PDF, enlaces de YouTube y subtítulos SRT'
    ]
  },
  {
    id: 'gemini-interactions-api',
    title: 'gemini-interactions-api',
    badge: 'Video y Audio Omni',
    summary: 'Impulsa interacciones conversacionales con gemini-omni-1.2-flash para animar fotos a video en 16:9/9:16, múltiples resoluciones y audio sincronizado.',
    installCommand: 'npx skills add google-gemini/gemini-skills --skill gemini-interactions-api',
    sampleCliCommand: 'POST /v1beta/interactions { model: "gemini-omni-1.2-flash", aspect_ratio: "16:9" }',
    highlights: [
      'Soporta video horizontal 16:9 y vertical 9:16',
      'Anima a partir de fotos de referencia',
      'Edición continua con previous_interaction_id'
    ]
  },
  {
    id: 'gemini-api-dev',
    title: 'gemini-api-dev',
    badge: 'SDK Principal',
    summary: 'Buenas prácticas para integrar la API de Gemini con Búsqueda de Google, esquemas JSON estrictos y respuestas en streaming.',
    installCommand: 'npx skills add google-gemini/gemini-skills --skill gemini-api-dev',
    sampleCliCommand: 'Firebase.ai.generativeModel("gemini-4-hydrogen", tools = listOf(Tool.googleSearch()))',
    highlights: [
      'Fundamentación con Búsqueda de Google y citas',
      'Esquemas JSON estrictos con responseSchema',
      'Patrones automáticos de respaldo entre modelos'
    ]
  },
  {
    id: 'gemini-live-api-dev',
    title: 'gemini-live-api-dev',
    badge: 'Tiempo Real',
    summary: 'Patrones de transmisión WebSocket bidireccional de baja latencia para voz en vivo, cámara y agentes conversacionales.',
    installCommand: 'npx skills add google-gemini/gemini-skills --skill gemini-live-api-dev',
    sampleCliCommand: 'wss://generativelanguage.googleapis.com/ws/...BidiGenerateContent',
    highlights: [
      'Streaming bidireccional de audio y video',
      'Detección de voz e interrupción natural',
      'Síntesis de audio nativo en tiempo real'
    ]
  }
];

export const QUICK_SEARCH_QUERIES = [
  '¿Qué instala npx skills add google-gemini/gemini-skills --skill gemini-api-cli y cómo se usa?',
  '¿Cuáles son los parámetros de gemini-omni-1.2-flash en la API Interactions para generar video?',
  '¿Cómo funciona Google Search Grounding en Gemini con gemini-4-hydrogen?',
  'Muestra comandos prácticos de gemini-api-cli para generar multimedia y transcribir'
];

export const VIDEO_MODELS: VideoModelOption[] = [
  {
    id: 'veo-3.0-generate-001',
    label: 'Veo 3.0 HD',
    badge: 'Ultra Realista',
    description: 'Generación cinematográfica de video fotorrealista a 720p/1080p con movimiento de cámara 3D.'
  },
  {
    id: 'gemini-3-pro-image',
    label: 'Nano Banana Pro',
    badge: 'Morfismo Óptico',
    description: 'Animación y morphing directo de imagen a secuencia de video de alta fluidez.'
  },
  {
    id: 'firebase-ai-motion',
    label: 'Gemini Motion',
    badge: 'Baja Latencia',
    description: 'Renderizado dinámico de iluminación, partículas y paneos suaves en tiempo récord.'
  },
  {
    id: 'gemini-38-flash-director',
    label: 'Gemini Director',
    badge: 'Edición Inteligente',
    description: 'Control de cámara orbital, dolly zoom y transiciones de iluminación cinematográfica.'
  }
];

export const MOTION_PRESETS = [
  'Zoom cinematográfico lento hacia el sujeto con luz cálida de atardecer',
  'Efecto vértigo dolly-zoom suave con partículas flotantes doradas',
  'Ambiente nocturno cyberpunk con reflejos neón y lluvia ligera en movimiento',
  'Órbita de estudio 360° con bokeh luminoso y barras de cine anamórficas',
  'Paneo lateral fluido con brisa de hora dorada y contraste cinematográfico',
  'Transformar la iluminación en escena mágica brillante con resplandor suave'
];
