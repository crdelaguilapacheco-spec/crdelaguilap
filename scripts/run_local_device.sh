#!/usr/bin/env bash
set -euo pipefail

APP_ID="com.aistudio.skillforge.kxmzpq"
APK_PATH="apk/SkillForge_v1.2.0.apk"

echo "=== SkillForge: Instalación local en teléfono físico (sin emulador) ==="

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: 'adb' no está instalado o no figura en el PATH."
  echo "Instala Android Platform Tools o abre el proyecto en Android Studio."
  exit 1
fi

echo "Buscando teléfono físico conectado por USB..."
if ! adb -d get-state >/dev/null 2>&1; then
  echo "No se detectó un dispositivo Android físico por USB."
  echo "1. Activa 'Opciones de desarrollador' y 'Depuración por USB' en tu teléfono."
  echo "2. Conéctalo por cable USB y acepta la huella de depuración en la pantalla."
  exit 1
fi

if [[ -f "$APK_PATH" ]]; then
  echo "Instalando APK precompilado ($APK_PATH) en el dispositivo físico..."
  adb -d install -r "$APK_PATH"
else
  echo "Compilando e instalando en el dispositivo físico con Gradle..."
  chmod +x ./gradlew
  ./gradlew :app:assembleDebug
  adb -d install -r app/build/outputs/apk/debug/app-debug.apk
fi

echo "Abriendo SkillForge en tu teléfono..."
adb -d shell am start -n "$APP_ID/com.example.MainActivity"
echo "¡Listo! SkillForge se está ejecutando en tu dispositivo físico."
