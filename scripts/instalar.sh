#!/usr/bin/env bash
# Instalación de Muralla con ADB (Linux / macOS). Pon muralla.apk en la misma carpeta.
set -e
cd "$(dirname "$0")"
PKG=io.github.julianruler3.muralla

echo "Antes de seguir, en el móvil:"
echo " - Quita TODAS las cuentas (Google, Xiaomi, etc.)"
echo " - Borra el Segundo espacio y las Apps duales"
echo " - Activa Depuración USB, Instalar vía USB y Depuración USB (ajustes de seguridad)"
read -rp "Pulsa Intro para continuar..."

adb devices
echo "[1/5] Instalando..."
adb install -r -g muralla.apk
echo "[2/5] Permisos..."
adb shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell dumpsys deviceidle whitelist +$PKG || true
echo "[3/5] Accesibilidad..."
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.WatchService
adb shell settings put secure accessibility_enabled 1
echo "[4/5] Propietario del dispositivo..."
adb shell dpm set-device-owner $PKG/.AdminReceiver
echo "[5/5] Abriendo la app..."
adb shell am start -n $PKG/.MainActivity
echo "LISTO. Ahora la otra persona crea la contraseña en la app."
