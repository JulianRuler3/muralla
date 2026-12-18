package io.github.julianruler3.muralla

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log

/** Mantiene encendido el servicio de accesibilidad (necesita WRITE_SECURE_SETTINGS dado por ADB). */
object A11y {
    fun component(ctx: Context) = ComponentName(ctx, WatchService::class.java)

    fun canWrite(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun enabledList(ctx: Context): List<String> =
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotBlank() }

    fun isEnabled(ctx: Context): Boolean {
        val me = component(ctx)
        val on = Settings.Secure.getInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        return on && enabledList(ctx).any { ComponentName.unflattenFromString(it) == me }
    }

    fun ensureEnabled(ctx: Context) {
        if (!Store.isActive(ctx) || !canWrite(ctx) || isEnabled(ctx)) return
        try {
            val me = component(ctx)
            val list = enabledList(ctx).filter { ComponentName.unflattenFromString(it) != me } + me.flattenToString()
            Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list.joinToString(":"))
            Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } catch (t: Throwable) {
            Log.w("Muralla", "No se pudo reactivar la accesibilidad", t)
        }
    }

    fun disable(ctx: Context) {
        if (!canWrite(ctx)) return
        try {
            val me = component(ctx)
            val list = enabledList(ctx).filter { ComponentName.unflattenFromString(it) != me }
            Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list.joinToString(":"))
        } catch (t: Throwable) {
            Log.w("Muralla", "No se pudo desactivar la accesibilidad", t)
        }
    }
}
