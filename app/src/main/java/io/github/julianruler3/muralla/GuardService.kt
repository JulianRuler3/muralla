package io.github.julianruler3.muralla

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings

/**
 * Servicio siempre encendido: si alguien apaga la accesibilidad la vuelve a encender,
 * y cuando se instala una app nueva vuelve a aplicar las reglas (TikTok, navegadores).
 */
class GuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    private val a11yObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.postDelayed({ A11y.ensureEnabled(this@GuardService) }, 300)
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.postDelayed({ Policy.apply(this@GuardService) }, 1500)
        }
    }

    private val periodic = object : Runnable {
        override fun run() {
            A11y.ensureEnabled(this@GuardService)
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        goForeground()
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, a11yObserver,
        )
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED), false, a11yObserver,
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(packageReceiver, filter, RECEIVER_EXPORTED)
        else registerReceiver(packageReceiver, filter)
        handler.post(periodic)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Store.isActive(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        A11y.ensureEnabled(this)
        return START_STICKY
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(a11yObserver)
        try { unregisterReceiver(packageReceiver) } catch (_: Throwable) {}
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Protección activa", NotificationManager.IMPORTANCE_MIN),
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Muralla está activa")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, n)
        }
    }

    companion object {
        private const val CHANNEL = "guard"
        private const val ID = 1

        fun start(ctx: Context) {
            if (!Store.isActive(ctx)) return
            try {
                ctx.startForegroundService(Intent(ctx, GuardService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
