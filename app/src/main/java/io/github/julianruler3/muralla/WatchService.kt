package io.github.julianruler3.muralla

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Lee lo que hay en pantalla:
 *  - cierra TikTok (app o web),
 *  - cierra cualquier página o app que muestre un aviso de verificación de edad,
 *  - impide entrar en la pantalla de Ajustes que desactiva o desinstala Muralla.
 */
class WatchService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pendingPkg: String? = null
    private var lastBlock = 0L

    private var active = false
    private var browsers: Set<String> = emptySet()
    private var blocked: List<String> = emptyList()
    private var allowed: List<String> = emptyList()
    private var extraPhrases: List<String> = emptyList()
    private var browsersLoadedAt = 0L

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }

    private val scanRunnable = Runnable {
        val pkg = pendingPkg ?: return@Runnable
        pendingPkg = null
        scan(pkg)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Store.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        reload()
        if (active) GuardService.start(this)
    }

    override fun onDestroy() {
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun reload() {
        active = Store.isActive(this)
        blocked = Policy.blockedDomains(this)
        allowed = Store.allowDomains(this)
        extraPhrases = Store.extraPhrases(this)
        browsersLoadedAt = 0L
    }

    private fun browserSet(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (browsersLoadedAt == 0L || now - browsersLoadedAt > 5 * 60_000) {
            browsers = try { Policy.browsers(this) + Policy.CHROME } catch (t: Throwable) { setOf(Policy.CHROME) }
            browsersLoadedAt = now
        }
        return browsers
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!active || event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return

        if (pkg in Policy.TIKTOK) {
            block("TikTok está bloqueado.", leaveApp = true)
            return
        }
        // Esperar a que la página termine de cambiar antes de leerla.
        pendingPkg = pkg
        handler.removeCallbacks(scanRunnable)
        val delay = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) 150L else 400L
        handler.postDelayed(scanRunnable, delay)
    }

    private fun scan(pkg: String) {
        val root = try { rootInActiveWindow } catch (t: Throwable) { null } ?: return
        val rootPkg = root.packageName?.toString() ?: pkg
        if (rootPkg == packageName) return

        val sb = StringBuilder()
        var urlText: String? = null
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 3000) {
            val n = stack.removeLast()
            visited++
            val id = n.viewIdResourceName
            if (urlText == null && id != null && URL_IDS.any { id.endsWith(it) }) {
                urlText = n.text?.toString()
            }
            n.text?.let { sb.append(it).append('\n') }
            n.contentDescription?.let { sb.append(it).append('\n') }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        val text = Text.normalize(sb.toString())

        if (rootPkg in SETTINGS_PKGS) {
            guardSettings(text)
            return
        }

        val isBrowser = rootPkg in browserSet()
        val host = urlText?.let { Text.hostOf(it) }
        if (host != null && Text.hostMatches(host, blocked)) {
            block("Esta web está bloqueada.", leaveApp = false)
            return
        }
        if (host != null && allowed.isNotEmpty() && Text.hostMatches(host, allowed)) return

        if (Text.looksLikeAgeGate(text, isBrowser, extraPhrases)) {
            block("Esta página pide verificar la edad.", leaveApp = !isBrowser)
        }
    }

    /** Impide abrir la página de Ajustes que apagaría o quitaría Muralla. */
    private fun guardSettings(text: String) {
        if (!text.contains("muralla")) return
        if (SETTINGS_DANGER.any { text.contains(it) }) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun block(reason: String, leaveApp: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlock < 1200) return
        lastBlock = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (leaveApp) performGlobalAction(GLOBAL_ACTION_HOME)
        handler.postDelayed({
            try {
                startActivity(
                    Intent(this, BlockedActivity::class.java)
                        .putExtra(BlockedActivity.EXTRA_REASON, reason)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            } catch (_: Throwable) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }, 250)
    }

    override fun onInterrupt() {}

    companion object {
        private val URL_IDS = listOf(
            ":id/url_bar",                       // Chrome y derivados
            ":id/mozac_browser_toolbar_url_view", // Firefox
            ":id/url_field",
            ":id/location_bar_edit_text",
            ":id/url",
            ":id/search_box_text",
        )
        private val SETTINGS_PKGS = setOf(
            "com.android.settings",
            "com.miui.securitycenter",
            "com.miui.securitycore",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
        )
        // Solo las pantallas concretas de Muralla (no toda la lista de apps o de accesibilidad).
        private val SETTINGS_DANGER = listOf(
            "usar muralla", "use muralla", "atajo de muralla", "muralla shortcut",
            "desinstalar muralla", "uninstall muralla", "forzar detencion", "force stop",
            "borrar datos", "clear data", "borrar almacenamiento", "clear storage",
        )
    }
}
