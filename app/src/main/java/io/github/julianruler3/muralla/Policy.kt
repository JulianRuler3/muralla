package io.github.julianruler3.muralla

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.Log

/** Todo lo que se aplica como propietario del dispositivo. */
object Policy {
    private const val TAG = "Muralla"
    const val CHROME = "com.android.chrome"
    const val FAMILY_DNS = "family.adguard-dns.com"

    val TIKTOK = setOf(
        "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.trill",
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
    )
    val BASE_DOMAINS = listOf("tiktok.com", "tiktokv.com", "tiktokcdn.com", "vm.tiktok.com")

    private val RESTRICTIONS = listOf(
        UserManager.DISALLOW_SAFE_BOOT,
        UserManager.DISALLOW_FACTORY_RESET,
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS,
        UserManager.DISALLOW_DEBUGGING_FEATURES,
        UserManager.DISALLOW_ADD_USER,
        UserManager.DISALLOW_ADD_MANAGED_PROFILE,
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
        UserManager.DISALLOW_APPS_CONTROL,
    )

    fun admin(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)
    fun dpm(ctx: Context): DevicePolicyManager =
        ctx.getSystemService(DevicePolicyManager::class.java)

    fun isOwner(ctx: Context) = dpm(ctx).isDeviceOwnerApp(ctx.packageName)

    fun blockedDomains(ctx: Context) = BASE_DOMAINS + Store.extraDomains(ctx)

    /** Apps que abren páginas web (navegadores). */
    fun browsers(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val result = mutableSetOf<String>()
        for (url in listOf("http://example.com", "https://example.com")) {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            pm.queryIntentActivities(i, PackageManager.MATCH_ALL)
                .forEach { result.add(it.activityInfo.packageName) }
        }
        return result
    }

    private fun installed(ctx: Context, pkg: String) = try {
        ctx.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Aplica (o vuelve a aplicar) todas las reglas. Seguro de llamar muchas veces. */
    fun apply(ctx: Context) {
        if (!isOwner(ctx) || !Store.isActive(ctx)) return
        val dpm = dpm(ctx)
        val admin = admin(ctx)

        for (r in RESTRICTIONS) safe("restriction $r") { dpm.addUserRestriction(admin, r) }
        safe("install apps") {
            if (Store.blockInstalls(ctx)) dpm.addUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
            else dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
        }

        // VPN: permitida o no según los ajustes. El filtro por pantalla y las reglas de Chrome
        // siguen funcionando con VPN; solo el DNS familiar deja de aplicarse mientras está activa.
        safe("vpn") {
            if (Store.allowVpn(ctx)) dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
            else dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
        }

        safe("uninstall") { dpm.setUninstallBlocked(admin, ctx.packageName, true) }
        safe("notif") {
            if (Build.VERSION.SDK_INT >= 33) {
                dpm.setPermissionGrantState(
                    admin, ctx.packageName, Manifest.permission.POST_NOTIFICATIONS,
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED,
                )
            }
        }

        safe("dns") {
            if (Store.familyDns(ctx)) dpm.setGlobalPrivateDnsModeSpecifiedHost(admin, FAMILY_DNS)
            else dpm.setGlobalPrivateDnsModeOpportunistic(admin)
        }

        safe("chrome") { dpm.setApplicationRestrictions(admin, CHROME, chromePolicy(ctx)) }

        // Apps suspendidas: TikTok y, si se ha elegido, todos los navegadores salvo Chrome.
        val wanted = mutableSetOf<String>()
        TIKTOK.filterTo(wanted) { installed(ctx, it) }
        if (Store.blockOtherBrowsers(ctx)) {
            browsers(ctx).filterTo(wanted) { it != CHROME && it != ctx.packageName }
        }
        val before = Store.suspended(ctx)
        val toRelease = before - wanted
        safe("unsuspend") {
            if (toRelease.isNotEmpty()) dpm.setPackagesSuspended(admin, toRelease.toTypedArray(), false)
        }
        var failed = emptyArray<String>()
        safe("suspend") {
            if (wanted.isNotEmpty()) failed = dpm.setPackagesSuspended(admin, wanted.toTypedArray(), true)
        }
        Store.setSuspended(ctx, wanted - failed.toSet())
        // Impedir que se desinstale TikTok para reinstalarlo «limpio».
        for (p in wanted) safe("block uninstall $p") { dpm.setUninstallBlocked(admin, p, true) }

        A11y.ensureEnabled(ctx)
    }

    private fun chromePolicy(ctx: Context) = Bundle().apply {
        putStringArray("URLBlocklist", blockedDomains(ctx).distinct().toTypedArray())
        putInt("SafeSitesFilterBehavior", 1)      // filtro de contenido adulto de Google
        putBoolean("ForceGoogleSafeSearch", true)
        putInt("IncognitoModeAvailability", 1)    // sin modo incógnito
        putString("DnsOverHttpsMode", "off")      // que use el DNS del sistema (filtro familiar)
        putBoolean("BrowserGuestModeEnabled", false)
    }

    /** Quita todas las reglas y deja de ser propietario del dispositivo. */
    @Suppress("DEPRECATION")
    fun removeAll(ctx: Context) {
        if (!isOwner(ctx)) return
        val dpm = dpm(ctx)
        val admin = admin(ctx)
        for (r in RESTRICTIONS + UserManager.DISALLOW_INSTALL_APPS + UserManager.DISALLOW_CONFIG_VPN) {
            safe("clear $r") { dpm.clearUserRestriction(admin, r) }
        }
        val suspended = Store.suspended(ctx)
        safe("unsuspend all") {
            if (suspended.isNotEmpty()) dpm.setPackagesSuspended(admin, suspended.toTypedArray(), false)
        }
        for (p in suspended + ctx.packageName) safe("allow uninstall $p") { dpm.setUninstallBlocked(admin, p, false) }
        Store.setSuspended(ctx, emptySet())
        safe("chrome clear") { dpm.setApplicationRestrictions(admin, CHROME, Bundle()) }
        safe("dns clear") { dpm.setGlobalPrivateDnsModeOpportunistic(admin) }
        Store.setActive(ctx, false)
        A11y.disable(ctx)
        safe("clear owner") { dpm.clearDeviceOwnerApp(ctx.packageName) }
    }

    private inline fun safe(what: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.w(TAG, "No se pudo aplicar: $what", t)
        }
    }
}
