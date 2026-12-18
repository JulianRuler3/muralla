# Muralla

App de Android para bloquear TikTok y las páginas que piden verificar la edad, que no se puede
desactivar sin la contraseña de otra persona. Pensada para el Xiaomi 13T (HyperOS); necesita
Android 10 o superior.

## Qué hace

- **TikTok**: suspende la app, bloquea `tiktok.com` en Chrome y cierra la web en cualquier navegador.
- **Avisos de edad**: lee el texto de la pantalla y cierra cualquier página (o app) que muestre un
  aviso tipo «Soy mayor de 18 / Entrar / Salir», aunque la dirección no lo diga.
- **Chrome con reglas**: filtro de contenido adulto de Google, búsqueda segura obligatoria,
  sin modo incógnito y sin «DNS seguro» propio.
- **Solo Chrome** (opcional): suspende los demás navegadores.
- **DNS familiar** (opcional): `family.adguard-dns.com` para todo el móvil, sin poder cambiarlo.
- **VPN permitida** (opcional): se puede usar VPN y todo sigue filtrando (lectura de pantalla,
  reglas de Chrome, TikTok). Solo el DNS familiar no actúa mientras la VPN está encendida.
  Si se desmarca la opción, se prohíben las VPN.
- **Cierra las salidas**: sin modo seguro, sin restablecer desde Ajustes, sin opciones de
  desarrollador, sin segundo espacio y sin poder desinstalar Muralla.
- Si alguien apaga la accesibilidad, Muralla la vuelve a encender sola.

Todo se quita desde la propia app con la contraseña (**Quitar todo**).

> ⚠️ Si se pierde la contraseña, la única salida es borrar el móvil desde el modo recuperación
> (botón de encendido + subir volumen). Que la otra persona la guarde bien.

## Instalación (una sola vez, con un ordenador)

### 1. Prepara el móvil

1. Si tienes **Reality** o **Acutis Firewall**, quítalos antes (necesitarás sus contraseñas).
2. **Ajustes → Cuentas y sincronización**: quita **todas** las cuentas (Google, Xiaomi, WhatsApp
   Business, etc.). Tus datos no se pierden: al final las vuelves a añadir.
3. Borra el **Segundo espacio** y desactiva las **Apps duales** si las usas.
4. **Ajustes → Sobre el teléfono** → toca 7 veces «Versión de HyperOS».
5. **Ajustes → Ajustes adicionales → Opciones de desarrollador**: activa
   **Depuración USB**, **Instalar vía USB** y **Depuración USB (ajustes de seguridad)**.
   Xiaomi pide la tarjeta SIM y la cuenta Xiaomi para estos dos últimos: actívalos **antes** de
   quitar la cuenta Xiaomi.

### 2. Prepara el ordenador (Windows)

1. Descarga **SDK Platform-Tools** de Google (busca «Android SDK Platform-Tools») y descomprímelo.
2. En [Releases](../../releases) descarga `muralla.apk` y `instalar-windows.bat`.
3. Pon los dos archivos **dentro** de la carpeta `platform-tools`.

### 3. Activa Muralla

1. Conecta el móvil por USB y, si pregunta, acepta «Permitir depuración USB».
2. Haz doble clic en `instalar-windows.bat` y sigue lo que dice.
3. Al final se abre Muralla en el móvil con todo en ✅ salvo «Protección».
4. **La otra persona** crea la contraseña en la app → se activa la protección.
5. Ya puedes volver a añadir tus cuentas.

### Si falla `dpm set-device-owner`

- `already some accounts on the device` → queda alguna cuenta: revisa Ajustes → Cuentas
  (también apps como Telegram o la de Xiaomi).
- `already several users on the device` → borra el Segundo espacio / Apps duales.
- `Not allowed` en HyperOS → comprueba «Depuración USB (ajustes de seguridad)».

## Cambiar ajustes o quitarla

Abre Muralla → contraseña → **Ajustes**. Ahí puedes añadir webs bloqueadas, webs permitidas
(por si alguna tienda pide la edad), frases extra, cambiar la contraseña o **Quitar todo**.

## Actualizar

Cada versión se firma con una clave nueva, así que para actualizar: **Quitar todo** →
desinstalar → instalar la nueva con el mismo script.

## Límites

- El aviso de edad se detecta por el texto: una página adulta sin aviso no se detecta por esto
  (para eso están el filtro de Chrome y el DNS familiar).
- Algunas webs normales que piden la edad (bebidas, videojuegos) también se cierran: añádelas a
  «Webs permitidas».
- El modo recuperación de Xiaomi siempre permite borrar el móvil entero.
