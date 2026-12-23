package io.github.likith007.opendevicemask.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import io.github.likith007.opendevicemask.App
import io.github.likith007.opendevicemask.model.AppConfig
import io.github.likith007.opendevicemask.model.IdentitySnapshot
import io.github.likith007.opendevicemask.model.SpoofProfile
import io.github.likith007.opendevicemask.ui.tools.MaskWidgetProvider
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SaveResult(
    val localOk: Boolean,
    val remoteSynced: Boolean,
    val message: String
)

data class LogEntry(
    val timestamp: Long,
    val level: String,
    val pkg: String,
    val hook: String,
    val detail: String
) {
    fun formattedTime(): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        return fmt.format(Date(timestamp))
    }

    fun toJson(): JSONObject = JSONObject()
        .put("t", timestamp)
        .put("l", level)
        .put("p", pkg)
        .put("h", hook)
        .put("d", detail)

    companion object {
        fun fromJson(obj: JSONObject): LogEntry = LogEntry(
            timestamp = obj.optLong("t", System.currentTimeMillis()),
            level = obj.optString("l", "INFO"),
            pkg = obj.optString("p", "OpenDeviceMask"),
            hook = obj.optString("h", "Core"),
            detail = obj.optString("d", "")
        )
    }
}

object ConfigStore {

    const val PREFS_NAME = "open_device_mask_cfg"
    const val KEY_CONFIG_JSON = "config_json"
    private const val PREFS_LOGS = "open_device_mask_logs"
    private const val KEY_LOGS_JSON = "logs_json"
    private const val KEY_HISTORY_JSON = "history_json"
    private const val KEY_CONFIG_BACKUP = "config_last_good"
    private const val MAX_LOGS = 200
    private const val MAX_HISTORY = 5

    @SuppressLint("WorldReadableFiles")
    private fun localPrefs(context: Context): SharedPreferences {
        val deCtx = context.createDeviceProtectedStorageContext()
        return try {
            @Suppress("DEPRECATION")
            deCtx.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            deCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun logPrefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_LOGS, Context.MODE_PRIVATE)

    fun parseConfig(raw: String?): AppConfig? {
        if (raw.isNullOrBlank()) return null
        return try {
            AppConfig.fromJson(JSONObject(raw))
        } catch (_: Throwable) {
            null
        }
    }

    fun load(context: Context): AppConfig {
        val raw = localPrefs(context).getString(KEY_CONFIG_JSON, null)
        parseConfig(raw)?.let { return it }
        if (!raw.isNullOrBlank()) {
            // Stored config exists but is unreadable: recover the last confirmed save, not defaults.
            parseConfig(logPrefs(context).getString(KEY_CONFIG_BACKUP, null))?.let { return it }
        }
        return AppConfig.defaultConfig()
    }

    // commit() is intentional: its result decides whether success is reported to the user.
    @SuppressLint("ApplySharedPref")
    fun save(context: Context, config: AppConfig): SaveResult {
        val stamped = config.copy(updatedAt = System.currentTimeMillis())
        val json = stamped.toJson().toString()
        val localOk = try {
            // commit() keeps the synchronous success/failure result that
            // SaveResult reports back to the UI.
            localPrefs(context).edit().putString(KEY_CONFIG_JSON, json).commit()
        } catch (_: Throwable) {
            false
        }

        if (localOk) {
            try {
                logPrefs(context).edit().putString(KEY_CONFIG_BACKUP, json).apply()
            } catch (_: Throwable) {
                // Backup is best-effort
            }
        }

        var remoteSynced = false
        val svc = App.xposedService
        if (svc != null) {
            remoteSynced = try {
                val remote = svc.getRemotePreferences(PREFS_NAME)
                remote.edit().putString(KEY_CONFIG_JSON, json).apply()
                true
            } catch (_: Throwable) {
                false
            }
        }

        try {
            MaskWidgetProvider.refreshAll(context)
        } catch (_: Throwable) {
            // Best-effort widget refresh
        }

        val msg = when {
            !localOk -> "Failed to write local config"
            remoteSynced -> "Saved; sent to Xposed RemotePreferences (delivery not confirmed)"
            svc != null -> "Saved locally (RemotePreferences sync failed)"
            else -> "Saved locally (connect LSPosed/Vector to sync)"
        }
        return SaveResult(localOk, remoteSynced, msg)
    }

    fun syncOnServiceBind(context: Context, service: io.github.libxposed.service.XposedService? = App.xposedService) {
        val svc = service ?: App.xposedService ?: return
        val raw = localPrefs(context).getString(KEY_CONFIG_JSON, null) ?: return
        // Never publish a corrupt stored blob to target processes; use the backup if needed.
        val validRaw = if (parseConfig(raw) != null) raw
        else logPrefs(context).getString(KEY_CONFIG_BACKUP, null)?.takeIf { parseConfig(it) != null } ?: return
        try {
            svc.getRemotePreferences(PREFS_NAME).edit().putString(KEY_CONFIG_JSON, validRaw).apply()
        } catch (_: Throwable) {}
    }

    fun exportJson(context: Context): String = load(context).toJson().toString(2)

    fun importJson(context: Context, raw: String): Result<AppConfig> {
        val outcome = ConfigValidator.validate(raw)
        if (outcome is ConfigValidator.ImportOutcome.Rejected) {
            return Result.failure(IllegalArgumentException(outcome.reason))
        }
        val accepted = outcome as ConfigValidator.ImportOutcome.Accepted
        val saved = save(context, accepted.config)
        return if (saved.localOk) Result.success(accepted.config)
        else Result.failure(IllegalStateException(saved.message))
    }

    fun previewImport(raw: String): Result<AppConfig> =
        when (val outcome = ConfigValidator.validate(raw)) {
            is ConfigValidator.ImportOutcome.Accepted -> Result.success(outcome.config)
            is ConfigValidator.ImportOutcome.Rejected ->
                Result.failure(IllegalArgumentException(outcome.reason))
        }

    // Identity History (last 5 snapshots)
    fun pushHistory(context: Context, label: String, profile: SpoofProfile) {
        try {
            val current = loadHistory(context).toMutableList()
            val prevTop = current.firstOrNull()?.profile?.toJson()?.toString()
            if (prevTop == profile.toJson().toString()) return
            current.add(0, IdentitySnapshot(System.currentTimeMillis(), label, profile))
            val trimmed = current.take(MAX_HISTORY)
            val arr = JSONArray()
            trimmed.forEach { arr.put(it.toJson()) }
            logPrefs(context).edit().putString(KEY_HISTORY_JSON, arr.toString()).apply()
        } catch (_: Throwable) {
            // Ignore history write error
        }
    }

    fun loadHistory(context: Context): List<IdentitySnapshot> {
        val raw = logPrefs(context).getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<IdentitySnapshot>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    IdentitySnapshot.fromJson(obj)?.let { out.add(it) }
                }
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun clearHistory(context: Context) {
        logPrefs(context).edit().remove(KEY_HISTORY_JSON).apply()
    }

    fun appendLog(context: Context, level: String, pkg: String, hook: String, detail: String) {
        try {
            val current = loadLogs(context).toMutableList()
            current.add(0, LogEntry(System.currentTimeMillis(), level, pkg, hook, detail))
            val trimmed = current.take(MAX_LOGS)
            val arr = JSONArray()
            trimmed.forEach { arr.put(it.toJson()) }
            logPrefs(context).edit().putString(KEY_LOGS_JSON, arr.toString()).apply()
        } catch (_: Throwable) {
            // Ignore logging failures
        }
    }

    fun loadLogs(context: Context): List<LogEntry> {
        val raw = logPrefs(context).getString(KEY_LOGS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<LogEntry>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { list.add(LogEntry.fromJson(it)) }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun clearLogs(context: Context) {
        logPrefs(context).edit().remove(KEY_LOGS_JSON).apply()
    }
}
