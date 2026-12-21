package io.github.likith007.opendevicemask.ui.tools

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import io.github.likith007.opendevicemask.BuildConfig
import io.github.likith007.opendevicemask.R
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.ui.MainActivity

class MaskWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_RANDOMIZE) {
            // SECURITY: this receiver must stay exported for APPWIDGET_UPDATE,
            // so any installed app could broadcast the internal randomize action.
            // Accept it only when the sender is our own process, the system
            // launcher widget host, or an explicit permission holder.
            val sender = intent.getStringExtra(Intent.EXTRA_PACKAGE_NAME)
            val callerIsSelf = context.packageName == BuildConfig.APPLICATION_ID
            val senderOk = sender == null || sender == context.packageName ||
                context.checkPermission(
                    "io.github.likith007.opendevicemask.permission.CONTROL_WIDGET",
                    android.os.Process.myPid(),
                    android.os.Process.myUid()
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!callerIsSelf && !senderOk) {
                android.util.Log.w("MaskWidget", "Ignored foreign broadcast from $sender")
                return
            }
            val cfg = ConfigStore.load(context)
            ConfigStore.pushHistory(context, "Before Widget Random", cfg.globalProfile)
            val randomized = Randomizer.randomizeAllUnpinned(cfg.globalProfile)
            ConfigStore.save(context, cfg.copy(globalProfile = randomized))
            Toast.makeText(context, "OpenDeviceMask IDs randomized", Toast.LENGTH_SHORT).show()
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_RANDOMIZE = "io.github.likith007.opendevicemask.ACTION_WIDGET_RANDOMIZE"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val cn = ComponentName(context, MaskWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, mgr, id)
            }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val cfg = ConfigStore.load(context)
            val profile = cfg.globalProfile
            val dev = DeviceProfiles.byId(profile.deviceId)
            val ctry = CountryProfiles.byIsoAndOperator(
                profile.countryIso,
                profile.valueOf(FieldKey.OPERATOR_NAME)
            )
            val views = RemoteViews(context.packageName, R.layout.widget_mask)
            views.setTextViewText(R.id.widgetTitle, dev.label)
            views.setTextViewText(
                R.id.widgetSubtitle,
                "${ctry.flag} ${ctry.iso} • ${ctry.operatorName} • ${cfg.targetPackages.size} app(s)"
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                101,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, openPi)

            val randIntent = Intent(context, MaskWidgetProvider::class.java).apply {
                action = ACTION_RANDOMIZE
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            val randPi = PendingIntent.getBroadcast(
                context,
                102,
                randIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetBtnRandom, randPi)

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
