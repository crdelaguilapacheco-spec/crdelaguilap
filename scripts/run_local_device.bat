@echo off
setlocal

set APP_ID=com.aistudio.skillforge.kxmzpq
set APK_PATH=apk\SkillForge_v1.2.0.apk

echo === SkillForge: Instalacion local en telefono fisico (sin emulador) ===

where adb >nul 2>nul
if %errorlevel% neq 0 (
    echo Error: 'adb' no esta instalado o no figura en el PATH.
    exit /b 1
)

echo Buscando telefono fisico conectado por USB...
adb -d get-state >nul 2>nul
if %errorlevel% neq 0 (
    echo No se detecto un dispositivo Android fisico por USB.
    echo 1. Activa 'Opciones de desarrollador' y 'Depuracion por USB' en tu telefono.
    echo 2. Conectalo por cable USB y acepta el dialogo de confianza en la pantalla.
    exit /b 1
)

if exist "%APK_PATH%" (
    echo Instalando APK precompilado (%APK_PATH%) en el dispositivo fisico...
    adb -d install -r "%APK_PATH%"
) else (
    echo Compilando APK con Gradle...
    call gradlew.bat :app:assembleDebug
    if %errorlevel% neq 0 exit /b %errorlevel%
    adb -d install -r app\build\outputs\apk\debug\app-debug.apk
)

echo Abriendo SkillForge en tu telefono...
adb -d shell am start -n "%APP_ID%/com.example.MainActivity"
echo Listo. SkillForge se esta ejecutando en tu dispositivo fisico.
