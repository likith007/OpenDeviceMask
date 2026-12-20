package io.github.openmask.ui.tools

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.openmask.App
import io.github.openmask.BuildConfig
import io.github.openmask.R
import io.github.openmask.core.ConfigStore
import io.github.openmask.core.Randomizer
import io.github.openmask.model.AppConfig
import io.github.openmask.model.DeviceProfiles
import io.github.openmask.model.FieldKey
import io.github.openmask.model.ThemeMode
import io.github.openmask.ui.ConfigAware
import io.github.openmask.ui.MainActivity
import io.github.openmask.ui.theme.StatusTone
import io.github.openmask.ui.theme.ThemeHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ToolsFragment : Fragment(), ConfigAware {

    private lateinit var content: LinearLayout
    private var logFilter: String = "ALL"
    private var pendingOverlayEnable = false

    private val exportJsonLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@registerForActivityResult
            val ctx = requireContext()
            try {
                val json = ConfigStore.exportJson(ctx)
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                ConfigStore.appendLog(ctx, "OK", "OpenDeviceMask", "Export", "Saved JSON backup")
                Toast.makeText(ctx, "Backup exported", Toast.LENGTH_SHORT).show()
                render()
            } catch (t: Throwable) {
                Toast.makeText(ctx, "Export failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

    private val importJsonLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            val ctx = requireContext()
            val act = activity as? MainActivity ?: return@registerForActivityResult
            try {
                val raw = ctx.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                } ?: ""
                val preview = ConfigStore.previewImport(raw)
                if (preview.isFailure) {
                    Toast.makeText(ctx, "Invalid JSON backup: ${preview.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    return@registerForActivityResult
                }
                val parsed = preview.getOrThrow()
                val dev = DeviceProfiles.byId(parsed.globalProfile.deviceId)
                MaterialAlertDialogBuilder(ctx)
                    .setTitle("Import Backup Preview")
                    .setMessage(
                        "Global Device: ${dev.label}\n" +
                            "Custom Profiles: ${parsed.customProfiles.size}\n" +
                            "Target Apps: ${parsed.targetPackages.size}\n" +
                            "Theme: ${parsed.themeMode.label}\n\n" +
                            "Replace your current settings with this backup?"
                    )
                    .setPositiveButton("Import") { _, _ ->
                        ConfigStore.appendLog(ctx, "OK", "OpenDeviceMask", "Import", "Loaded JSON backup")
                        act.replaceConfigFromImport(parsed)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } catch (t: Throwable) {
                Toast.makeText(ctx, "Import failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

    private val exportLogsLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@registerForActivityResult
            val ctx = requireContext()
            try {
                val logs = ConfigStore.loadLogs(ctx)
                val body = if (logs.isEmpty()) {
                    "No diagnostic log entries."
                } else {
                    logs.joinToString("\n") {
                        "[${it.formattedTime()}][${it.level}][${it.pkg}] ${it.hook}: ${it.detail}"
                    }
                }
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(ctx, "Logs exported", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(ctx, "Log export failed: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val scroll = NestedScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
        }
        content = ThemeHelper.column(ctx, 16)
        scroll.addView(content)
        render()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        val act = activity as? MainActivity ?: return
        if (pendingOverlayEnable) {
            pendingOverlayEnable = false
            if (Settings.canDrawOverlays(requireContext())) {
                act.saveAndApplyImmediate({ it.copy(floatingEnabled = true) })
                FloatingButtonService.start(requireContext())
            } else {
                Toast.makeText(requireContext(), "Overlay permission not granted", Toast.LENGTH_SHORT).show()
                render()
            }
        }
    }

    override fun onStateUpdated() {
        if (isAdded && ::content.isInitialized) render()
    }

    private fun render() {
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val cfg = act.draftConfig
        val light = ThemeHelper.isLight(cfg)
        val profile = act.activeProfile()
        val masked = cfg.privacyMask

        content.removeAllViews()

        // Header
        val header = ThemeHelper.column(ctx, 0).apply {
            setPadding(0, ThemeHelper.dp(ctx, 4), 0, ThemeHelper.dp(ctx, 14))
        }
        header.addView(TextView(ctx).apply {
            text = "Tools"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        header.addView(TextView(ctx).apply {
            text = "Royal themes, stealth, self-test, logs & backup"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(ThemeHelper.muted(ctx))
        })
        content.addView(header)

        // 1. Visual 2-Column Royal Gradient Theme Swatch Grid (10 Themes)
        val themeCard = ThemeHelper.card(ctx)
        val thCol = ThemeHelper.column(ctx, 16)
        val thHead = ThemeHelper.row(ctx)
        thHead.addView(ThemeHelper.sectionLabel(ctx, "Royal & Signature Themes"))
        thHead.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        thHead.addView(ThemeHelper.pill(ctx, "${ThemeMode.entries.size} THEMES", StatusTone.OK, light))
        thCol.addView(thHead)
        thCol.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(1, ThemeHelper.dp(ctx, 10))
        })

        ThemeMode.entries.chunked(2).forEach { pair ->
            val gridRow = ThemeHelper.row(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = ThemeHelper.dp(ctx, 8) }
            }
            pair.forEachIndexed { colIdx, mode ->
                val swatch = buildThemeSwatch(ctx, act, mode, cfg.themeMode == mode, cfg.pureOledBlack)
                gridRow.addView(
                    swatch,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (colIdx == 0) marginEnd = ThemeHelper.dp(ctx, 4) else marginStart = ThemeHelper.dp(ctx, 4)
                    }
                )
            }
            thCol.addView(gridRow)
        }

        if (!light) {
            thCol.addView(
                buildSwitchRow(
                    ctx,
                    "Pure Black OLED canvas",
                    "Turns any dark theme background to #000000 while keeping gradient accents",
                    cfg.pureOledBlack
                ) { checked ->
                    act.saveAndApplyImmediate({ it.copy(pureOledBlack = checked) }, recreateUi = true)
                }
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            thCol.addView(
                buildSwitchRow(
                    ctx,
                    "Material You dynamic colors",
                    "Accent follows wallpaper while status pills stay fixed",
                    cfg.useDynamicColors
                ) { checked ->
                    act.saveAndApplyImmediate({ it.copy(useDynamicColors = checked) }, recreateUi = true)
                }
            )
        }
        thCol.addView(
            buildSwitchRow(
                ctx,
                "Compact density mode",
                "Tighter card spacing to fit more fields on screen",
                cfg.compactMode
            ) { checked ->
                act.saveAndApplyImmediate({ it.copy(compactMode = checked) })
            }
        )
        thCol.addView(
            buildSwitchRow(
                ctx,
                "Privacy ID mask",
                "Mask IMEI, EID, Serial, MAC & Phone for safe screenshots",
                cfg.privacyMask
            ) { checked ->
                act.saveAndApplyImmediate({ it.copy(privacyMask = checked) })
            }
        )
        thCol.addView(
            buildSwitchRow(
                ctx,
                "Recents Privacy Shield (FLAG_SECURE)",
                "Hides app preview in Android Recents & blocks screenshots",
                cfg.secureScreen
            ) { checked ->
                act.saveAndApplyImmediate({ it.copy(secureScreen = checked) })
            }
        )
        themeCard.addView(thCol)
        content.addView(themeCard, ThemeHelper.cardParams(ctx, 12))

        // 2. Live Self-Test (Real vs Target comparison)
        val selfTestCard = ThemeHelper.card(ctx)
        val stCol = ThemeHelper.column(ctx, 16)
        val stHead = ThemeHelper.row(ctx)
        stHead.addView(ThemeHelper.sectionLabel(ctx, "Self-Test • Real vs Spoofed"))
        stHead.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        stHead.addView(
            ThemeHelper.pill(
                ctx,
                if (App.xposedService != null) "CONNECTED" else "LOCAL",
                if (App.xposedService != null) StatusTone.OK else StatusTone.IDLE,
                light
            )
        )
        stCol.addView(stHead)
        stCol.addView(TextView(ctx).apply {
            text = "Compares your real hardware baseline against active profile (${profile.name}). Green READY means target apps receive the spoofed value."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 10))
        })

        val checks = buildSelfTestRows(ctx, profile, masked)
        val reportLines = mutableListOf("OpenDeviceMask Self-Test (${BuildConfig.VERSION_NAME})")
        checks.forEachIndexed { idx, rowData ->
            reportLines.add("${rowData.label}: real='${rowData.real}' | target='${rowData.target}' | ${rowData.status}")
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 6))
            }
            val top = ThemeHelper.row(ctx)
            top.addView(TextView(ctx).apply {
                text = rowData.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(ThemeHelper.onSurface(ctx))
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            top.addView(ThemeHelper.pill(ctx, rowData.status, rowData.tone, light))
            row.addView(top)
            row.addView(
                ThemeHelper.monoText(
                    ctx,
                    "Real:   ${rowData.real}\nTarget: ${rowData.target}",
                    11f,
                    ThemeHelper.muted(ctx)
                ).apply {
                    setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
                }
            )
            stCol.addView(row)
            if (idx < checks.lastIndex) {
                stCol.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        ThemeHelper.dp(ctx, 1)
                    )
                    setBackgroundColor(ThemeHelper.outline(ctx))
                })
            }
        }
        stCol.addView(
            ThemeHelper.outlinedButton(ctx, "Copy Report", R.drawable.ic_copy) {
                ThemeHelper.copyToClipboard(ctx, "Self-Test Report", reportLines.joinToString("\n"))
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = ThemeHelper.dp(ctx, 10) }
            }
        )
        selfTestCard.addView(stCol)
        content.addView(selfTestCard, ThemeHelper.cardParams(ctx, 12))

        // 3. Shortcuts, Widget & Helpers
        val scCard = ThemeHelper.card(ctx)
        val scCol = ThemeHelper.column(ctx, 16)
        scCol.addView(ThemeHelper.sectionLabel(ctx, "Shortcuts, Widget & Helpers"))
        scCol.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(1, ThemeHelper.dp(ctx, 6))
        })
        scCol.addView(
            buildSwitchRow(
                ctx,
                "Floating shortcut pill",
                "Tap to open, double-tap to randomize, long-press to close",
                cfg.floatingEnabled && Settings.canDrawOverlays(ctx)
            ) { checked ->
                if (checked) {
                    if (Settings.canDrawOverlays(ctx)) {
                        act.saveAndApplyImmediate({ it.copy(floatingEnabled = true) })
                        FloatingButtonService.start(ctx)
                    } else {
                        pendingOverlayEnable = true
                        try {
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                data = Uri.parse("package:${ctx.packageName}")
                            })
                        } catch (_: Throwable) {
                            pendingOverlayEnable = false
                            Toast.makeText(ctx, "Grant overlay permission in Settings", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    FloatingButtonService.stop(ctx)
                    act.saveAndApplyImmediate({ it.copy(floatingEnabled = false) })
                }
            }
        )
        scCol.addView(
            buildSwitchRow(
                ctx,
                "Optional root force-stop",
                "Enables Save & Restart dock, inline Force-Stop & Restart All",
                cfg.rootForceStopEnabled
            ) { checked ->
                act.saveAndApplyImmediate({ it.copy(rootForceStopEnabled = checked) })
            }
        )
        scCol.addView(TextView(ctx).apply {
            text = "Home Screen Widget: Long-press your launcher → Widgets → OpenDeviceMask (4×1) for 1-tap Randomize."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 4))
        })
        scCol.addView(
            ThemeHelper.tonalButton(ctx, "Add Quick Settings Tile") {
                requestQuickSettingsTile(ctx)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = ThemeHelper.dp(ctx, 8) }
            }
        )
        scCard.addView(scCol)
        content.addView(scCard, ThemeHelper.cardParams(ctx, 12))

        // 4. Backup & Restore (Auto-Versioned + Import Preview)
        val bkCard = ThemeHelper.card(ctx)
        val bkCol = ThemeHelper.column(ctx, 16)
        bkCol.addView(ThemeHelper.sectionLabel(ctx, "JSON Backup & Restore"))
        bkCol.addView(TextView(ctx).apply {
            text = "Exports all profiles, favorites, target apps, pins & royal theme settings via Android SAF (zero storage permission)."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 10))
        })
        val bkRow = ThemeHelper.row(ctx)
        bkRow.addView(
            ThemeHelper.primaryButton(ctx, "Export JSON") {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportJsonLauncher.launch("OpenDeviceMask-v${BuildConfig.VERSION_NAME}-$dateTag.json")
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        bkRow.addView(
            ThemeHelper.tonalButton(ctx, "Import JSON") {
                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        bkRow.addView(
            ThemeHelper.outlinedButton(ctx, "Reset") {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle("Reset all settings?")
                    .setMessage("Restores default Global profile and clears target app selection.")
                    .setPositiveButton("Reset") { _, _ ->
                        act.replaceConfigFromImport(AppConfig.defaultConfig())
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }.apply { maxLines = 1 }
        )
        bkCol.addView(bkRow)
        bkCard.addView(bkCol)
        content.addView(bkCard, ThemeHelper.cardParams(ctx, 12))

        // 5. Diagnostics Log Viewer
        val logCard = ThemeHelper.card(ctx)
        val logCol = ThemeHelper.column(ctx, 16)
        val logHead = ThemeHelper.row(ctx)
        logHead.addView(ThemeHelper.sectionLabel(ctx, "Diagnostics Log"))
        logHead.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        logHead.addView(
            ThemeHelper.iconButton(ctx, R.drawable.ic_sync, "Refresh logs", sizeDp = 32) { render() }
        )
        logCol.addView(logHead)

        val filterRow = ChipGroup(ctx).apply {
            isSingleLine = true
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 6)
            setPadding(0, ThemeHelper.dp(ctx, 8), 0, ThemeHelper.dp(ctx, 8))
        }
        listOf("ALL", "OK", "WARN", "ERROR", "INFO").forEach { lvl ->
            val sel = logFilter == lvl
            filterRow.addView(Chip(ctx).apply {
                text = lvl
                isCheckable = true
                isChecked = sel
                isClickable = true
                chipStrokeWidth = ThemeHelper.dp(ctx, 1).toFloat()
                chipStrokeColor = ColorStateList.valueOf(
                    if (sel) ThemeHelper.primary(ctx) else ThemeHelper.outline(ctx)
                )
                chipBackgroundColor = ColorStateList.valueOf(
                    if (sel) ThemeHelper.primaryContainer(ctx) else ThemeHelper.surfaceHigh(ctx)
                )
                setTextColor(
                    if (sel) ThemeHelper.onPrimaryContainer(ctx) else ThemeHelper.onSurface(ctx)
                )
                setOnClickListener {
                    logFilter = lvl
                    render()
                }
            })
        }
        val filterScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
        }
        filterScroll.addView(filterRow)
        logCol.addView(filterScroll)

        val allLogs = ConfigStore.loadLogs(ctx)
        val shownLogs = if (logFilter == "ALL") allLogs else allLogs.filter { it.level.equals(logFilter, ignoreCase = true) }
        val logWell = ThemeHelper.card(ctx, elevated = true, cornerDp = 12)
        val logText = if (shownLogs.isEmpty()) {
            "No local events recorded yet.\nNote: In-target hook logs appear inside LSPosed/Vector Logs (tag: OpenDeviceMask)."
        } else {
            shownLogs.take(40).joinToString("\n") {
                "${it.formattedTime()} [${it.level}] ${it.hook}: ${it.detail}"
            }
        }
        logWell.addView(
            ThemeHelper.monoText(ctx, logText, 10.5f, ThemeHelper.muted(ctx)).apply {
                val p = ThemeHelper.dp(ctx, 10)
                setPadding(p, p, p, p)
                maxLines = 24
            }
        )
        logCol.addView(logWell, ThemeHelper.cardParams(ctx, 10))

        val logBtns = ThemeHelper.row(ctx)
        logBtns.addView(
            ThemeHelper.outlinedButton(ctx, "Export .txt") {
                exportLogsLauncher.launch("opendevice-mask-logs.txt")
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        logBtns.addView(
            ThemeHelper.outlinedButton(ctx, "Clear") {
                ConfigStore.clearLogs(ctx)
                render()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = ThemeHelper.dp(ctx, 6)
            }
        )
        logCol.addView(logBtns)
        logCard.addView(logCol)
        content.addView(logCard, ThemeHelper.cardParams(ctx, 12))

        // 6. About
        val aboutCard = ThemeHelper.card(ctx)
        val abCol = ThemeHelper.column(ctx, 16)
        abCol.addView(ThemeHelper.sectionLabel(ctx, "About OpenDeviceMask"))
        abCol.addView(TextView(ctx).apply {
            text = "v${BuildConfig.VERSION_NAME} Royal Edition (build ${BuildConfig.VERSION_CODE}) • MIT"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 4))
        })
        abCol.addView(
            ThemeHelper.monoText(
                ctx,
                "Package: ${BuildConfig.APPLICATION_ID}\n" +
                    "Framework: ${App.getFrameworkSummary()}\n" +
                    "Presets: ${DeviceProfiles.all.size} devices • ${ThemeMode.entries.size} royal themes • ${FieldKey.entries.size} hooks\n" +
                    "API: libxposed 101 + legacy 82/100\n" +
                    "Privacy: No INTERNET permission, no ads, no trackers",
                11f,
                ThemeHelper.muted(ctx)
            )
        )
        aboutCard.addView(abCol)
        content.addView(aboutCard, ThemeHelper.cardParams(ctx, 20))
    }

    private fun buildThemeSwatch(
        ctx: Context,
        act: MainActivity,
        mode: ThemeMode,
        selected: Boolean,
        pureOled: Boolean
    ): LinearLayout {
        val p = ThemeHelper.previewFor(mode)
        val fill = if (mode != ThemeMode.DAYLIGHT && pureOled) Color.BLACK else p.surface
        val strokeColor = if (selected) p.gradStart else ThemeHelper.outline(ctx)
        val strokePx = ThemeHelper.dp(ctx, if (selected) 2 else 1)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = ThemeHelper.dp(ctx, 11)
            setPadding(pad, pad, pad, pad)
            background = ThemeHelper.roundedBg(
                fill,
                ThemeHelper.dp(ctx, 16).toFloat(),
                strokeColor,
                strokePx
            )
            isClickable = true
            isFocusable = true
            ThemeHelper.attachSpringPress(this)
            setOnClickListener {
                ThemeHelper.haptic(it)
                if (!selected) {
                    act.saveAndApplyImmediate({ it.copy(themeMode = mode) }, recreateUi = true)
                }
            }

            // 135° gradient preview strip
            addView(View(ctx).apply {
                background = ThemeHelper.gradientBg(
                    intArrayOf(p.gradStart, p.gradEnd),
                    ThemeHelper.dp(ctx, 10).toFloat()
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    ThemeHelper.dp(ctx, 22)
                ).apply { bottomMargin = ThemeHelper.dp(ctx, 8) }
            })

            val titleRow = ThemeHelper.row(ctx)
            titleRow.addView(TextView(ctx).apply {
                text = mode.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
                setTextColor(p.text)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (selected) {
                titleRow.addView(TextView(ctx).apply {
                    text = "✓"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTextColor(p.gradStart)
                    setTypeface(typeface, Typeface.BOLD)
                })
            }
            addView(titleRow)

            addView(TextView(ctx).apply {
                text = mode.tagline
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f)
                setTextColor(Color.argb(175, Color.red(p.text), Color.green(p.text), Color.blue(p.text)))
                maxLines = 1
                setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
            })
        }
    }

    private fun buildSwitchRow(
        ctx: Context,
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout = ThemeHelper.row(ctx).apply {
        setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 6))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 10)
            }
        }
        col.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        col.addView(TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
        })
        addView(col)
        addView(MaterialSwitch(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        })
    }

    private fun requestQuickSettingsTile(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = ctx.getSystemService(StatusBarManager::class.java)
            if (sbm != null) {
                sbm.requestAddTileService(
                    ComponentName(ctx, QuickMaskTileService::class.java),
                    "DeviceMask",
                    Icon.createWithResource(ctx, R.drawable.ic_tile_mask),
                    ctx.mainExecutor
                ) { result ->
                    val msg = when (result) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Quick Settings tile added"
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Tile is already added"
                        else -> "Tile request dismissed"
                    }
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
                return
            }
        }
        Toast.makeText(
            ctx,
            "Pull down Quick Settings, tap Edit, and drag DeviceMask into your tiles.",
            Toast.LENGTH_LONG
        ).show()
    }

    @SuppressLint("PrivateApi") // android.os.SystemProperties is read-only here
    // (diagnostics self-test); reflection failure is caught and returns "".
    private fun readSysProp(key: String): String = try {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, key, "") as? String).orEmpty()
    } catch (_: Throwable) {
        ""
    }

    private fun buildSelfTestRows(
        ctx: Context,
        profile: io.github.openmask.model.SpoofProfile,
        masked: Boolean
    ): List<TestRow> {
        fun row(label: String, realVal: String, key: FieldKey): TestRow {
            val enabled = profile.isEnabled(key)
            val rawTarget = profile.valueOf(key)
            val targetShown = when {
                !enabled -> "OFF (passthrough)"
                rawTarget.isEmpty() -> "—"
                masked && key.isSensitive -> Randomizer.maskValue(rawTarget, key)
                else -> rawTarget
            }
            val realShown = when {
                realVal.isEmpty() -> "—"
                masked && key.isSensitive -> Randomizer.maskValue(realVal, key)
                else -> realVal
            }
            val status = when {
                !enabled -> "OFF" to StatusTone.IDLE
                realVal == rawTarget -> "SAME" to StatusTone.WARN
                else -> "READY" to StatusTone.OK
            }
            return TestRow(label, realShown, targetShown, status.first, status.second)
        }

        val realAndroidId = try {
            // Display-only in the self-test panel; not used for identity decisions.
        @SuppressLint("HardwareIds")
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        } catch (_: Throwable) {
            ""
        }
        val realDeviceName = try {
            Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME).orEmpty()
        } catch (_: Throwable) {
            ""
        }
        val realEsim = try {
            ctx.packageManager.hasSystemFeature("android.hardware.telephony.euicc").toString()
        } catch (_: Throwable) {
            "unknown"
        }

        return listOf(
            row("Model", Build.MODEL.orEmpty(), FieldKey.MODEL),
            row("Device Name", realDeviceName, FieldKey.DEVICE_NAME),
            row("Brand", Build.BRAND.orEmpty(), FieldKey.BRAND),
            row("Android Release", Build.VERSION.RELEASE.orEmpty(), FieldKey.RELEASE),
            row("Security Patch", Build.VERSION.SECURITY_PATCH.orEmpty(), FieldKey.SECURITY_PATCH),
            row("ro.build.fingerprint", readSysProp("ro.build.fingerprint").ifEmpty { Build.FINGERPRINT.orEmpty() }, FieldKey.FINGERPRINT),
            row("ro.csc.sales_code", readSysProp("ro.csc.sales_code"), FieldKey.CSC_SALES_CODE),
            row("Locale", Locale.getDefault().toLanguageTag(), FieldKey.LOCALE),
            row("TimeZone", TimeZone.getDefault().id, FieldKey.TIMEZONE),
            row("eSIM Feature", realEsim, FieldKey.ESIM_ENABLED),
            row("Android ID", realAndroidId, FieldKey.ANDROID_ID),
            row("HTTP Agent", System.getProperty("http.agent").orEmpty(), FieldKey.USER_AGENT)
        )
    }

    private data class TestRow(
        val label: String,
        val real: String,
        val target: String,
        val status: String,
        val tone: StatusTone
    )
}
