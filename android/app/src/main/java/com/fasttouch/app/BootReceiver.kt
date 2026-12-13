package com.fasttouch.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fasttouch.app.overlay.FastTouchOverlayService

/** Restores the gesture overlay after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> FastTouchOverlayService.syncServiceState(context)
        }
    }
}
