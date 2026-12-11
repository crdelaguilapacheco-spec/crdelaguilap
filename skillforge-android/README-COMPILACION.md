# SkillForge Android – compilación APK

Subproyecto Android independiente. La aplicación Kotlin existente en la raíz del repositorio no se modifica.

- Proveedor: OpenRouter
- Endpoint: `https://openrouter.ai/api/v1/chat/completions`
- Modelo inicial: `openai/gpt-4o-mini` (editable en la app)
- API Key guardada localmente cifrada con Android Keystore / EncryptedSharedPreferences.
- No se incluyen claves API en el APK ni en el repositorio.

Para compilar: GitHub → Actions → **Build SkillForge OpenRouter APK** → Run workflow. El archivo `app-debug.apk` se publica como artefacto descargable si la compilación termina correctamente.
