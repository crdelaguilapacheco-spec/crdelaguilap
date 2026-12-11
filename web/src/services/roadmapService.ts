import { GeneratedRoadmap, RoadmapStep } from '../types';

export async function generateRoadmap(topic: string, level: string): Promise<GeneratedRoadmap> {
  await new Promise(r => setTimeout(r, 600));

  const cleanTopic = topic.trim() || 'Desarrollo con Inteligencia Artificial';
  const modules: RoadmapStep[] = [
    {
      title: `Semana 1: Fundamentos Esenciales de ${cleanTopic}`,
      duration: '5 - 8 horas',
      topics: [
        'Introducción al ecosistema y conceptos clave',
        'Configuración del entorno de desarrollo y herramientas',
        'Primeros proyectos prácticos y pruebas unitarias'
      ],
      resources: [
        'Documentación oficial y guías de inicio rápido',
        'Repositorios de código abierto y ejemplos modelo'
      ]
    },
    {
      title: `Semana 2: Arquitectura y Patrones Modernos (${level})`,
      duration: '8 - 12 horas',
      topics: [
        'Diseño modular y separación de responsabilidades',
        'Integración de APIs y manejo asíncrono eficiente',
        'Manejo de estado reactivo y optimización de rendimiento'
      ],
      resources: [
        'Artículos técnicos y especificaciones de la industria',
        'Plantillas de arquitectura y buenas prácticas'
      ]
    },
    {
      title: `Semana 3: Integración Avanzada con Gemini y Modelos de Lenguaje`,
      duration: '10 - 14 horas',
      topics: [
        'Fundamentación con Google Search Grounding y recuperación',
        'Uso de Function Calling y esquemas JSON estrictos',
        'Generación multimodal (audio, imagen y video con Veo 3)'
      ],
      resources: [
        'Google AI Studio API Docs (ai.google.dev)',
        'Guía de prompts y evaluación de modelos'
      ]
    },
    {
      title: 'Semana 4: Proyecto Final, Despliegue y Publicación',
      duration: '12 - 16 horas',
      topics: [
        'Construcción de un producto completo funcional',
        'Pruebas de seguridad, validación de variables de entorno',
        'Despliegue a producción (Web, Android o Cloud Run)'
      ],
      resources: [
        'Checklist de lanzamiento y monitoreo',
        'Plataformas de hosting recomendadas (Firebase, Vercel)'
      ]
    }
  ];

  const markdown = [
    `# 🚀 Ruta de Aprendizaje: ${cleanTopic}`,
    `**Nivel:** ${level} | **Generado con:** SkillForge Gemini AI\n`,
    `## 📋 Resumen del Plan`,
    `Esta ruta estructurada te guiará paso a paso desde los conceptos clave hasta la construcción de soluciones completas listas para producción.\n`,
    ...modules.map((m, idx) => [
      `### Módulo ${idx + 1}: ${m.title}`,
      `*Duración sugerida: ${m.duration}*\n`,
      `**Temas clave:**`,
      ...m.topics.map(t => `- ${t}`),
      `\n**Recursos recomendados:**`,
      ...m.resources.map(r => `- ${r}`),
      ''
    ].join('\n'))
  ].join('\n');

  return {
    topic: cleanTopic,
    level,
    summary: `Plan de estudio de 4 semanas personalizado para dominar ${cleanTopic} en nivel ${level}.`,
    modules,
    markdown,
    createdAt: Date.now()
  };
}
