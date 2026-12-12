# SkillForge Android — revisión y compilación

## Qué contiene esta versión
- Aplicación Android Java con interfaz de chat.
- Endpoints compatibles con OpenAI Chat Completions (incluido OpenRouter y proveedores equivalentes).
- Guarda la clave API con AndroidX Security Crypto en el dispositivo.
- Permite guardar endpoint y modelo.
- El workflow compila el APK de la aplicación raíz y publica un artefacto verificable.

Esta versión **no implementa todavía** generación de imágenes ni animación de fotografía a vídeo. La presencia de nombres de proveedores en el selector no garantiza que todos acepten el mismo endpoint, modelo o método de autenticación; cada integración debe probarse con una clave y cuenta válidas.

## Compilar desde GitHub (también desde Android)
1. Sube el contenido de este proyecto a la raíz del repositorio (carpetas `app/`, `gradle/`, `.github/` y archivos `gradlew`, `build.gradle`, `settings.gradle`).
2. Abre GitHub → Actions → **Build SkillForge Android APK**.
3. Ejecuta **Run workflow** en la rama de revisión o espera el build automático al subir cambios.
4. Si el trabajo termina en verde, descarga `SkillForge-Android-debug-APK`.
5. Extrae `app-debug.apk` e instálalo en Android.

## Requisitos
- JDK 17.
- Android SDK Platform 35 y Build Tools 35.0.0.
- Android Gradle Plugin 8.7.3 y Gradle 8.9.

## Seguridad
- No se incluye ninguna API key en el código ni en el repositorio. Introduce una clave propia dentro de la app.
- Nunca publiques claves en GitHub. Si una clave real se compartió en un chat, repositorio o captura, revócala y genera otra.
- La app admite HTTP para servidores locales como Ollama; úsalo solo en una red privada y de confianza. Para proveedores externos, utiliza HTTPS.

## Criterio de verificación
La revisión estática y la validación de estructura no sustituyen una compilación. La versión solo se considera compilada cuando GitHub Actions termina correctamente y publica el artefacto APK.