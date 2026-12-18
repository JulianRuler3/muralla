@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
set PKG=io.github.julianruler3.muralla

where adb >nul 2>nul
if errorlevel 1 (
  if exist "%~dp0platform-tools\adb.exe" (
    set "PATH=%~dp0platform-tools;%PATH%"
  ) else (
    echo No encuentro adb. Descomprime platform-tools en esta misma carpeta.
    pause
    exit /b 1
  )
)

echo.
echo === Muralla: instalacion ===
echo Antes de seguir, en el movil:
echo  - Quita TODAS las cuentas (Google, Xiaomi, etc.) en Ajustes ^> Cuentas
echo  - Borra el Segundo espacio y las Apps duales
echo  - Activa Depuracion USB, Instalar via USB y Depuracion USB (ajustes de seguridad)
echo.
pause

adb devices
echo Si el movil pide permiso de depuracion, acepta y pulsa una tecla.
pause

echo [1/5] Instalando la app...
adb install -r -g muralla.apk || goto error

echo [2/5] Dando permisos...
adb shell pm grant %PKG% android.permission.WRITE_SECURE_SETTINGS || goto error
adb shell pm grant %PKG% android.permission.POST_NOTIFICATIONS
adb shell dumpsys deviceidle whitelist +%PKG%

echo [3/5] Activando la lectura de pantalla...
adb shell settings put secure enabled_accessibility_services %PKG%/%PKG%.WatchService || goto error
adb shell settings put secure accessibility_enabled 1

echo [4/5] Convirtiendo Muralla en propietaria del dispositivo...
adb shell dpm set-device-owner %PKG%/.AdminReceiver || goto error

echo [5/5] Abriendo la app...
adb shell am start -n %PKG%/.MainActivity

echo.
echo LISTO. Ahora la otra persona crea la contrasena en la app.
echo Despues ya puedes volver a anadir tus cuentas.
pause
exit /b 0

:error
echo.
echo Algo ha fallado. Copia el mensaje de arriba y mandaselo a Claude.
pause
exit /b 1
