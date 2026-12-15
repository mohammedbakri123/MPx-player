package com.mpx.player.ui.screens.settings.appicon

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Repairs launcher alias overrides after an app upgrade so exactly one icon remains active. */
class LauncherIconRepairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching { LauncherIconManager.reconcile(context) }
            .onFailure { Log.w("LauncherIcon", "Unable to reconcile launcher aliases after upgrade", it) }
    }
}
