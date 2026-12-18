package io.github.julianruler3.muralla

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver()

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Store.isActive(context)) return
        A11y.ensureEnabled(context)
        Policy.apply(context)
        GuardService.start(context)
    }
}
