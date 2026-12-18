package io.github.julianruler3.muralla

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Ajustes guardados y contraseña (solo se guarda un hash PBKDF2, nunca la contraseña). */
object Store {
    private const val FILE = "muralla"
    private const val ITERATIONS = 120_000
    const val MAX_FAILS = 5
    const val LOCKOUT_MS = 15 * 60 * 1000L

    fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---- Estado ----
    fun isActive(ctx: Context) = prefs(ctx).getBoolean("active", false)
    fun setActive(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("active", v).apply()

    fun blockOtherBrowsers(ctx: Context) = prefs(ctx).getBoolean("block_browsers", true)
    fun blockInstalls(ctx: Context) = prefs(ctx).getBoolean("block_installs", false)
    fun familyDns(ctx: Context) = prefs(ctx).getBoolean("family_dns", true)
    fun allowVpn(ctx: Context) = prefs(ctx).getBoolean("allow_vpn", true)

    fun extraDomains(ctx: Context) = lines(prefs(ctx).getString("extra_domains", "") ?: "")
    fun allowDomains(ctx: Context) = lines(prefs(ctx).getString("allow_domains", "") ?: "")
    fun extraPhrases(ctx: Context) = lines(prefs(ctx).getString("extra_phrases", "") ?: "")
        .map { Text.normalize(it) }.filter { it.length >= 4 }

    fun rawExtraDomains(ctx: Context) = prefs(ctx).getString("extra_domains", "") ?: ""
    fun rawAllowDomains(ctx: Context) = prefs(ctx).getString("allow_domains", "") ?: ""
    fun rawExtraPhrases(ctx: Context) = prefs(ctx).getString("extra_phrases", "") ?: ""

    fun saveSettings(
        ctx: Context,
        blockBrowsers: Boolean,
        blockInstalls: Boolean,
        familyDns: Boolean,
        allowVpn: Boolean,
        extraDomains: String,
        allowDomains: String,
        extraPhrases: String,
    ) {
        prefs(ctx).edit()
            .putBoolean("block_browsers", blockBrowsers)
            .putBoolean("block_installs", blockInstalls)
            .putBoolean("family_dns", familyDns)
            .putBoolean("allow_vpn", allowVpn)
            .putString("extra_domains", extraDomains)
            .putString("allow_domains", allowDomains)
            .putString("extra_phrases", extraPhrases)
            .apply()
    }

    /** Paquetes que Muralla ha suspendido, para poder reactivarlos luego. */
    fun suspended(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("suspended", emptySet())?.toSet() ?: emptySet()

    fun setSuspended(ctx: Context, s: Set<String>) =
        prefs(ctx).edit().putStringSet("suspended", s).apply()

    private fun lines(s: String): List<String> =
        s.split('\n', ',', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    // ---- Contraseña ----
    fun hasPassword(ctx: Context) = prefs(ctx).contains("pw_hash")

    fun setPassword(ctx: Context, password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(password, salt)
        prefs(ctx).edit()
            .putString("pw_salt", b64(salt))
            .putString("pw_hash", b64(hash))
            .putInt("fails", 0)
            .putLong("lock_until", 0)
            .apply()
    }

    /** Milisegundos que faltan de bloqueo por intentos fallidos (0 si se puede probar). */
    fun lockoutRemaining(ctx: Context): Long {
        val until = prefs(ctx).getLong("lock_until", 0)
        return (until - System.currentTimeMillis()).coerceAtLeast(0)
    }

    fun checkPassword(ctx: Context, password: String): Boolean {
        if (lockoutRemaining(ctx) > 0) return false
        val p = prefs(ctx)
        val salt = unb64(p.getString("pw_salt", null) ?: return false)
        val expected = unb64(p.getString("pw_hash", null) ?: return false)
        val ok = MessageDigest.isEqual(derive(password, salt), expected)
        if (ok) {
            p.edit().putInt("fails", 0).apply()
        } else {
            val fails = p.getInt("fails", 0) + 1
            val e = p.edit().putInt("fails", fails)
            if (fails >= MAX_FAILS) {
                e.putInt("fails", 0).putLong("lock_until", System.currentTimeMillis() + LOCKOUT_MS)
            }
            e.apply()
        }
        return ok
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
