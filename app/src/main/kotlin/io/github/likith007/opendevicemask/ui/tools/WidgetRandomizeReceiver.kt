package io.github.likith007.opendevicemask.ui.tools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.Randomizer

/** Non-exported: only reachable through the widget's own explicit PendingIntent. */
class WidgetRandomizeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MaskWidgetProvider.ACTION_RANDOMIZE) return
        val appCtx = context.applicationContext
        val pending = goAsync()
        Thread {
            var saved = false
            try {
                val cfg = ConfigStore.load(appCtx)
                ConfigStore.pushHistory(appCtx, "Before Widget Random", cfg.globalProfile)
                val randomized = Randomizer.randomizeAllUnpinned(cfg.globalProfile)
                saved = ConfigStore.save(appCtx, cfg.copy(globalProfile = randomized)).localOk
            } catch (_: Throwable) {
                saved = false
            } finally {
                val msg = if (saved) "OpenDeviceMask IDs randomized" else "Randomize failed: config not saved"
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                }
                pending.finish()
            }
        }.start()
    }
}
