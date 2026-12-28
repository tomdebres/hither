package com.tomdebres.hither.ready

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tomdebres.hither.HitherApplication
import kotlinx.coroutines.launch

/**
 * Hither has been updated: Android says so at once, without anybody opening it, and starts the process to say it.
 * That start takes what 0.8.2 and earlier put in Watch Next out (DECISIONS 454); this holds the process until it has.
 */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as HitherApplication
        val pending = goAsync()
        app.scope.launch {
            try {
                app.emptyingWatchNext.join()
            } finally {
                pending.finish()
            }
        }
    }
}
