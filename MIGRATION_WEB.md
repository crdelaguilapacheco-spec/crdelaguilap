# 🌐 Guía de Migración y Ejecución Web • SkillForge

Esta guía describe la arquitectura, configuración y despliegue de **SkillForge Web**, portando todas las capacidades de la aplicación Android a estándares web modernos.

---

## 📁 Estructura del Proyecto Web

Todo el código de la versión web reside de forma independiente en la carpeta `/web` para convivir armoniosamente con la aplicación Android sin interferir en los builds de Gradle:

```text
/
├── app/                  # Aplicación Android original (Kotlin, Compose M3, Gradle)
├── web/                  # Aplicación Web moderna (React 18, TypeScript, Vite, Tailwind)
│   ├── index.html        # Entrypoint web con tipografías Plus Jakarta Sans y JetBrains Mono
│   ├── standalone.html   # Vista previa ejecutable directamente con doble clic en el navegador
│   ├── package.json      # Dependencias y scripts (Vite, React, Lucide, Tailwind)
│   ├── vite.config.ts    # Configuración del servidor de desarrollo (puerto 3000)
│   ├── tailwind.config.js# Tokens de diseño y colores coincidentes con M3
│   └── src/
│       ├── types.ts      # Modelos de datos TypeScript (Skill, VideoClip, Roadmap, etc.)
│       ├── data/         # Catálogo oficial de habilidades Gemini y sugerencias
│       ├── services/
│       │   ├── geminiService.ts    # Google Search Grounding y generación Canvas/Veo Video
│       │   ├── roadmapService.ts   # Generación de rutas educativas y exportación Markdown
│       │   ├── shareService.ts     # Web Share API (navigator.share) y portapapeles
│       │   └── downloadService.ts  # Descarga nativa en navegador (Blob y <a download>)
│       └── components/
│           ├── Navigation.tsx         # Barra superior con cambio de pestañas y tema claro/oscuro
│           ├── SkillsExplorerTab.tsx  # Catálogo CLI y búsqueda fundamentada
│           ├── RoadmapTab.tsx         # Rutas de aprendizaje y exportación .md
│           ├── VideoStudioTab.tsx     # Estudio Foto a Video con cámara web y reproductor HTML5
│           ├── DownloadsTab.tsx       # Gestor y descargador de archivos web
│           └── SettingsTab.tsx        # Gestión de claves API (localStorage) y arquitectura
```

---

## 🔄 Tabla de Equivalencias (Android ➔ Web)

| Característica | Android (Kotlin / Compose) | Web (React / TypeScript) |
|---|---|---|
| **Interfaz y Componentes** | Jetpack Compose M3 (`Theme.kt`) | React 18 + Tailwind CSS con tokens M3 |
| **Búsqueda Fundamentada** | `Firebase.ai.generativeModel` + Search Grounding | Gemini REST API / Fetch con `google_search` |
| **Cámara y Fotos** | CameraX + `ActivityResultLauncher` | HTML5 `navigator.mediaDevices.getUserMedia` + `<input type="file">` |
| **Reproductor de Video** | `VideoView` / `AndroidView` | Etiqueta nativa `<video>` con controles y loop |
| **Descargas** | `MediaStore.Downloads` / `FileProvider` | `Blob` + `<a download="archivo">` (carpeta Descargas) |
| **Compartir Contenido** | `Intent.ACTION_SEND` + `FileProvider` | Web Share API (`navigator.share`) + `navigator.clipboard` |
| **Gestión de Claves** | `BuildConfig` / Secrets Gradle Plugin | `localStorage` seguro en el cliente o Cloud Run en backend |

---

## 🚀 Cómo Ejecutar la Versión Web

### Opción 1: Desarrollo Local Rápido (con Node.js y Vite)

1. Abre una terminal y navega a la carpeta `web`:
   ```bash
   cd web
   ```
2. Instala las dependencias:
   ```bash
   npm install
   ```
3. Inicia el servidor de desarrollo:
   ```bash
   npm run dev
   ```
4. Abre tu navegador en `http://localhost:3000` (o `http://localhost:5173`).

---

### Opción 2: Vista Previa Standalone Instantánea (Sin instalación)

Si deseas abrir la versión web sin ejecutar `npm install`:
- Abre directamente el archivo `web/standalone.html` en Google Chrome, Edge o Firefox.
- Contiene los módulos principales procesados con React y Tailwind vía CDN.

---

### Opción 3: Despliegue en la Nube (Producción)

#### A. Firebase Hosting
```bash
cd web
npm run build
npx firebase init hosting
# Selecciona "dist" como carpeta pública y responde 'y' a single-page app
npx firebase deploy --only hosting
```

#### B. Vercel
```bash
cd web
npx vercel
```

#### C. Netlify
```bash
cd web
npx netlify deploy --prod --dir=dist
```

---

## 🔒 Seguridad de Claves API

- En la versión web, puedes ingresar tu `GEMINI_API_KEY` en la pestaña **Ajustes**. Se guarda exclusivamente en el `localStorage` de tu propio navegador.
- Para entornos empresariales o despliegues comerciales, se recomienda utilizar el backend en `/backend` (Python o Cloud Run) para procesar las solicitudes a Gemini sin exponer la clave en el frontend web.
