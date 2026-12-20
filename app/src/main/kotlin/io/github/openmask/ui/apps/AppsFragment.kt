package io.github.openmask.ui.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.openmask.App
import io.github.openmask.BuildConfig
import io.github.openmask.R
import io.github.openmask.core.ConfigStore
import io.github.openmask.model.AppConfig
import io.github.openmask.model.SpoofProfile
import io.github.openmask.ui.ConfigAware
import io.github.openmask.ui.MainActivity
import io.github.openmask.ui.theme.StatusTone
import io.github.openmask.ui.theme.ThemeHelper
import java.util.concurrent.Executors

class AppsFragment : Fragment(), ConfigAware {

    private enum class Filter(val label: String) {
        ALL("All"),
        ENABLED("Enabled"),
        USER("User"),
        SYSTEM("System"),
        CUSTOM("Custom Profile"),
        SCOPE_GAP("Scope Gap")
    }

    private enum class SortMode(val label: String) {
        ENABLED_FIRST("Sort: Enabled"),
        ALPHA("Sort: A–Z"),
        CUSTOM_FIRST("Sort: Custom")
    }

    private data class AppEntry(
        val packageName: String,
        val label: String,
        val isSystem: Boolean
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val iconCache = LruCache<String, Drawable>(160)
    private var allApps: List<AppEntry> = emptyList()
    private var loaded = false
    private var activeFilter = Filter.USER
    private var sortMode = SortMode.ENABLED_FIRST
    private var searchQuery = ""

    private lateinit var subtitleView: TextView
    private lateinit var countPill: TextView
    private lateinit var sortPill: TextView
    private lateinit var scopeGapBanner: LinearLayout
    private lateinit var restartAllBtn: MaterialButton
    private lateinit var chipGroup: ChipGroup
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyView: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: AppsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ThemeHelper.dp(ctx, 16), ThemeHelper.dp(ctx, 16), ThemeHelper.dp(ctx, 16), 0)
        }

        // Header
        val header = ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 4), 0, ThemeHelper.dp(ctx, 12))
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "Target Apps"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        subtitleView = TextView(ctx).apply {
            text = "Dual-tick in LSPosed/Vector & here"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
            setTextColor(ThemeHelper.muted(ctx))
        }
        titleCol.addView(subtitleView)
        header.addView(titleCol)

        countPill = ThemeHelper.pill(ctx, "0 ON", StatusTone.IDLE, false)
        header.addView(countPill)
        header.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
        })
        header.addView(
            ThemeHelper.iconButton(ctx, R.drawable.ic_sync, "Reload installed apps") {
                loadInstalledApps()
            }
        )
        root.addView(header)

        // Sticky Search Bar + Sort Pill
        val searchRow = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 10) }
        }
        val searchInput = EditText(ctx).apply {
            hint = "Search app name or package ID"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setHintTextColor(ThemeHelper.muted(ctx))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            background = ThemeHelper.roundedBg(
                ThemeHelper.surfaceHigh(ctx),
                ThemeHelper.dp(ctx, 14).toFloat(),
                ThemeHelper.outline(ctx),
                ThemeHelper.dp(ctx, 1)
            )
            val h = ThemeHelper.dp(ctx, 14)
            val v = ThemeHelper.dp(ctx, 10)
            setPadding(h, v, h, v)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    searchQuery = s?.toString().orEmpty()
                    applyFilter()
                }
            })
        }
        sortPill = ThemeHelper.pill(ctx, sortMode.label, StatusTone.IDLE, false).apply {
            val h = ThemeHelper.dp(ctx, 11)
            val v = ThemeHelper.dp(ctx, 9)
            setPadding(h, v, h, v)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                ThemeHelper.haptic(it)
                val modes = SortMode.entries
                sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                renderHeaderAndChips()
                applyFilter()
            }
        }
        searchRow.addView(searchInput)
        searchRow.addView(sortPill)
        root.addView(searchRow)

        // Scope Gap Helper Banner (shown only when enabled apps are missing from LSPosed scope)
        scopeGapBanner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        root.addView(scopeGapBanner)

        // Optional one-tap Restart All Enabled Apps button
        restartAllBtn = ThemeHelper.tonalButton(ctx, "Force-Stop All Enabled", R.drawable.ic_sync) {
            (activity as? MainActivity)?.forceStopAllEnabledApps()
        }.apply {
            visibility = View.GONE
        }
        root.addView(restartAllBtn, ThemeHelper.cardParams(ctx, 10))

        // Filter Chips
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 10) }
        }
        chipGroup = ChipGroup(ctx).apply {
            isSingleLine = true
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 8)
        }
        chipScroll.addView(chipGroup)
        root.addView(chipScroll)

        progressBar = ProgressBar(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = ThemeHelper.dp(ctx, 24)
            }
        }
        root.addView(progressBar)

        emptyView = TextView(ctx).apply {
            text = "No apps match your filter."
            setTextColor(ThemeHelper.muted(ctx))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            gravity = Gravity.CENTER
            setPadding(0, ThemeHelper.dp(ctx, 32), 0, ThemeHelper.dp(ctx, 32))
            visibility = View.GONE
        }
        root.addView(emptyView)

        adapter = AppsAdapter()
        recyclerView = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            this.adapter = this@AppsFragment.adapter
            clipToPadding = false
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(recyclerView)

        renderHeaderAndChips()
        if (!loaded) {
            loadInstalledApps()
        } else {
            progressBar.visibility = View.GONE
            applyFilter()
        }
        return root
    }

    override fun onStateUpdated() {
        if (isAdded && ::chipGroup.isInitialized) {
            renderHeaderAndChips()
            applyFilter()
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun getCachedIcon(ctx: Context, packageName: String): Drawable? {
        iconCache.get(packageName)?.let { return it }
        return try {
            val d = ctx.packageManager.getApplicationIcon(packageName)
            iconCache.put(packageName, d)
            d
        } catch (_: Throwable) {
            null
        }
    }

    private fun loadInstalledApps() {
        if (!::progressBar.isInitialized) return
        progressBar.visibility = View.VISIBLE
        emptyView.visibility = View.GONE
        val appCtx = requireContext().applicationContext
        executor.execute {
            val pm = appCtx.packageManager
            val apps = try {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(0)
                }
                list
                    .filter { it.packageName != BuildConfig.APPLICATION_ID }
                    .map { info ->
                        val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                        val label = try {
                            pm.getApplicationLabel(info).toString()
                        } catch (_: Throwable) {
                            info.packageName
                        }
                        try {
                            iconCache.put(info.packageName, pm.getApplicationIcon(info))
                        } catch (_: Throwable) {
                            // Ignore missing icon
                        }
                        AppEntry(info.packageName, label, isSys)
                    }
                    .sortedWith(compareBy({ it.label.lowercase() }, { it.packageName }))
            } catch (_: Throwable) {
                emptyList()
            }

            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                allApps = apps
                loaded = true
                progressBar.visibility = View.GONE
                renderHeaderAndChips()
                applyFilter()
            }
        }
    }

    private fun renderHeaderAndChips() {
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val cfg = act.draftConfig
        val light = ThemeHelper.isLight(cfg)
        val xposedActive = App.xposedService != null
        val scope = App.getActiveScope()
        val missing = if (xposedActive) cfg.targetPackages.filterNot { scope.contains(it) }.sorted() else emptyList()
        val gapCount = missing.size

        val tone = when {
            gapCount > 0 -> StatusTone.WARN
            cfg.targetPackages.isNotEmpty() -> StatusTone.OK
            else -> StatusTone.IDLE
        }
        val (fg, bg) = ThemeHelper.statusColors(ctx, tone, light)
        countPill.text = "${cfg.targetPackages.size} ON"
        countPill.setTextColor(fg)
        countPill.background = ThemeHelper.roundedBg(
            bg,
            ThemeHelper.dp(ctx, 999).toFloat(),
            android.graphics.Color.argb(
                65,
                android.graphics.Color.red(fg),
                android.graphics.Color.green(fg),
                android.graphics.Color.blue(fg)
            ),
            ThemeHelper.dp(ctx, 1)
        )
        sortPill.text = sortMode.label
        subtitleView.text = if (gapCount > 0) {
            "$gapCount enabled app(s) missing LSPosed scope"
        } else {
            "Dual-tick in LSPosed/Vector & here (${allApps.size} apps)"
        }

        // Scope Gap Helper Banner
        scopeGapBanner.removeAllViews()
        if (gapCount > 0) {
            scopeGapBanner.visibility = View.VISIBLE
            val (wFg, wBg) = ThemeHelper.statusColors(ctx, StatusTone.WARN, light)
            val card = ThemeHelper.card(ctx, cornerDp = 16, strokeOverride = wFg, bgOverride = wBg)
            val row = ThemeHelper.row(ctx).apply {
                val p = ThemeHelper.dp(ctx, 12)
                setPadding(p, p, p, p)
            }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = ThemeHelper.dp(ctx, 8)
                }
            }
            col.addView(TextView(ctx).apply {
                text = "Tick in LSPosed/Vector Scope ($gapCount)"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(wFg)
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(
                ThemeHelper.monoText(
                    ctx,
                    missing.take(2).joinToString(", ") + if (missing.size > 2) " +${missing.size - 2}" else "",
                    11f,
                    ThemeHelper.muted(ctx)
                )
            )
            row.addView(col)
            row.addView(
                ThemeHelper.outlinedButton(ctx, "Copy", R.drawable.ic_copy) {
                    ThemeHelper.copyToClipboard(ctx, "Missing Scope", missing.joinToString("\n"))
                }.apply {
                    minHeight = ThemeHelper.dp(ctx, 34)
                    setPadding(ThemeHelper.dp(ctx, 10), 0, ThemeHelper.dp(ctx, 10), 0)
                }
            )
            card.addView(row)
            scopeGapBanner.addView(card, ThemeHelper.cardParams(ctx, 10))
        } else {
            scopeGapBanner.visibility = View.GONE
        }

        if (::restartAllBtn.isInitialized) {
            val showRestart = cfg.rootForceStopEnabled && cfg.targetPackages.isNotEmpty()
            restartAllBtn.visibility = if (showRestart) View.VISIBLE else View.GONE
            if (showRestart) {
                restartAllBtn.text = "Force-Stop All Enabled (${cfg.targetPackages.size})"
            }
        }

        chipGroup.removeAllViews()
        Filter.entries.forEach { f ->
            val selected = f == activeFilter
            val labelText = if (f == Filter.SCOPE_GAP && gapCount > 0) "${f.label} ($gapCount)" else f.label
            val chip = Chip(ctx).apply {
                text = labelText
                isCheckable = true
                isChecked = selected
                isClickable = true
                chipStrokeWidth = ThemeHelper.dp(ctx, 1).toFloat()
                chipStrokeColor = ColorStateList.valueOf(
                    if (selected) ThemeHelper.primary(ctx) else ThemeHelper.outline(ctx)
                )
                chipBackgroundColor = ColorStateList.valueOf(
                    if (selected) ThemeHelper.primaryContainer(ctx) else ThemeHelper.surfaceHigh(ctx)
                )
                setTextColor(
                    if (selected) ThemeHelper.onPrimaryContainer(ctx) else ThemeHelper.onSurface(ctx)
                )
                setOnClickListener {
                    ThemeHelper.haptic(it)
                    activeFilter = f
                    renderHeaderAndChips()
                    applyFilter()
                }
            }
            chipGroup.addView(chip)
        }
    }

    private fun applyFilter() {
        val act = activity as? MainActivity ?: return
        val cfg = act.draftConfig
        val xposedActive = App.xposedService != null
        val scope = App.getActiveScope()
        val q = searchQuery.trim().lowercase()

        val base = allApps.filter { app ->
            val enabled = cfg.targetPackages.contains(app.packageName)
            val customProfId = cfg.appProfileMap[app.packageName]
            val filterOk = when (activeFilter) {
                Filter.ALL -> true
                Filter.ENABLED -> enabled
                Filter.USER -> !app.isSystem
                Filter.SYSTEM -> app.isSystem
                Filter.CUSTOM -> customProfId != null && customProfId != SpoofProfile.GLOBAL_ID
                Filter.SCOPE_GAP -> enabled && xposedActive && !scope.contains(app.packageName)
            }
            val qOk = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            filterOk && qOk
        }

        val sorted = when (sortMode) {
            SortMode.ENABLED_FIRST -> base.sortedWith(
                compareByDescending<AppEntry> { cfg.targetPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() }
            )
            SortMode.ALPHA -> base.sortedBy { it.label.lowercase() }
            SortMode.CUSTOM_FIRST -> base.sortedWith(
                compareByDescending<AppEntry> {
                    val p = cfg.appProfileMap[it.packageName]
                    p != null && p != SpoofProfile.GLOBAL_ID
                }.thenByDescending { cfg.targetPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() }
            )
        }

        adapter.submit(sorted, cfg, xposedActive, scope)
        emptyView.visibility = if (loaded && sorted.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showAppSheet(entry: AppEntry) {
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx)
        val cfg = act.draftConfig
        val light = ThemeHelper.isLight(cfg)
        val enabled = cfg.targetPackages.contains(entry.packageName)
        val assignedId = cfg.appProfileMap[entry.packageName] ?: SpoofProfile.GLOBAL_ID
        val xposedActive = App.xposedService != null
        val inScope = App.getActiveScope().contains(entry.packageName)

        val root = ThemeHelper.column(ctx, 16).apply {
            setBackgroundColor(ThemeHelper.surface(ctx))
        }

        val header = ThemeHelper.row(ctx).apply {
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 12))
        }
        header.addView(ImageView(ctx).apply {
            getCachedIcon(ctx, entry.packageName)?.let { setImageDrawable(it) }
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 44), ThemeHelper.dp(ctx, 44)).apply {
                marginEnd = ThemeHelper.dp(ctx, 12)
            }
        })
        val infoCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(TextView(ctx).apply {
            text = entry.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        infoCol.addView(
            ThemeHelper.monoText(ctx, entry.packageName, 11.5f, ThemeHelper.muted(ctx)).apply {
                maxLines = 1
                setOnClickListener {
                    ThemeHelper.copyToClipboard(ctx, "package", entry.packageName)
                }
            }
        )
        header.addView(infoCol)
        root.addView(header)

        // Enable switch card
        val toggleCard = ThemeHelper.card(ctx, elevated = true, cornerDp = 14)
        val toggleRow = ThemeHelper.row(ctx).apply {
            val p = ThemeHelper.dp(ctx, 12)
            setPadding(p, p, p, p)
        }
        val toggleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
        }
        toggleCol.addView(TextView(ctx).apply {
            text = "Spoof this app"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        toggleCol.addView(TextView(ctx).apply {
            text = when {
                !xposedActive -> "Remember to tick in LSPosed/Vector scope too"
                inScope -> "LSPosed/Vector scope confirmed"
                else -> "Missing in LSPosed/Vector scope!"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(
                if (xposedActive && !inScope) {
                    ThemeHelper.statusColors(ctx, StatusTone.WARN, light).first
                } else {
                    ThemeHelper.muted(ctx)
                }
            )
        })
        toggleRow.addView(toggleCol)
        toggleRow.addView(MaterialSwitch(ctx).apply {
            isChecked = enabled
            setOnCheckedChangeListener { _, checked ->
                act.mutateDraft { c ->
                    val nextTargets = c.targetPackages.toMutableSet()
                    if (checked) nextTargets.add(entry.packageName) else nextTargets.remove(entry.packageName)
                    c.copy(targetPackages = nextTargets)
                }
            }
        })
        toggleCard.addView(toggleRow)
        root.addView(toggleCard, ThemeHelper.cardParams(ctx, 12))

        // Assigned Profile selector
        root.addView(ThemeHelper.sectionLabel(ctx, "Assigned Profile").apply {
            setPadding(ThemeHelper.dp(ctx, 2), 0, 0, ThemeHelper.dp(ctx, 6))
        })
        val profScroll = NestedScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 12) }
        }
        val profChipGroup = ChipGroup(ctx).apply {
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 8)
            chipSpacingVertical = ThemeHelper.dp(ctx, 6)
        }
        cfg.allProfiles().forEach { prof ->
            val selected = prof.id == assignedId
            profChipGroup.addView(Chip(ctx).apply {
                text = prof.name
                isCheckable = true
                isChecked = selected
                isClickable = true
                chipStrokeWidth = ThemeHelper.dp(ctx, 1).toFloat()
                chipStrokeColor = ColorStateList.valueOf(
                    if (selected) ThemeHelper.primary(ctx) else ThemeHelper.outline(ctx)
                )
                chipBackgroundColor = ColorStateList.valueOf(
                    if (selected) ThemeHelper.primaryContainer(ctx) else ThemeHelper.surfaceHigh(ctx)
                )
                setTextColor(
                    if (selected) ThemeHelper.onPrimaryContainer(ctx) else ThemeHelper.onSurface(ctx)
                )
                setOnClickListener {
                    ThemeHelper.haptic(it)
                    act.mutateDraft { c ->
                        val nextMap = c.appProfileMap.toMutableMap()
                        if (prof.id == SpoofProfile.GLOBAL_ID) {
                            nextMap.remove(entry.packageName)
                        } else {
                            nextMap[entry.packageName] = prof.id
                        }
                        c.copy(appProfileMap = nextMap)
                    }
                    dialog.dismiss()
                }
            })
        }
        profScroll.addView(profChipGroup)
        root.addView(profScroll)

        // Quick action row
        val btnRow = ThemeHelper.row(ctx)
        btnRow.addView(
            ThemeHelper.outlinedButton(ctx, "App Info") {
                openAppInfo(ctx, entry.packageName)
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        btnRow.addView(
            ThemeHelper.tonalButton(ctx, if (cfg.rootForceStopEnabled) "Force-Stop" else "Copy ID") {
                if (cfg.rootForceStopEnabled) {
                    forceStopWithRoot(ctx, entry.packageName)
                } else {
                    ThemeHelper.copyToClipboard(ctx, "package", entry.packageName)
                }
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        btnRow.addView(
            ThemeHelper.primaryButton(ctx, "Launch") {
                launchPackage(ctx, entry.packageName)
                dialog.dismiss()
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.show()
    }

    private fun openAppInfo(ctx: Context, packageName: String) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            })
        } catch (_: Throwable) {
            Toast.makeText(ctx, "Unable to open App Info", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchPackage(ctx: Context, packageName: String) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            Toast.makeText(ctx, "No launcher activity for $packageName", Toast.LENGTH_SHORT).show()
        }
    }

    private fun forceStopWithRoot(ctx: Context, packageName: String) {
        if (!SAFE_PKG_REGEX.matches(packageName)) {
            Toast.makeText(ctx, "Invalid package name", Toast.LENGTH_SHORT).show()
            return
        }
        val appCtx = ctx.applicationContext
        executor.execute {
            val ok = try {
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop $packageName"))
                proc.waitFor() == 0
            } catch (_: Throwable) {
                false
            }
            ConfigStore.appendLog(
                appCtx,
                if (ok) "OK" else "WARN",
                packageName,
                "ForceStop",
                if (ok) "Stopped via root shell" else "Root force-stop failed"
            )
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                Toast.makeText(
                    appCtx,
                    if (ok) "Force-stopped $packageName" else "Root failed — opening App Info",
                    Toast.LENGTH_SHORT
                ).show()
                if (!ok) openAppInfo(requireContext(), packageName)
            }
        }
    }

    private inner class AppsAdapter : RecyclerView.Adapter<AppsAdapter.Holder>() {

        private var items: List<AppEntry> = emptyList()
        private var config: AppConfig = AppConfig.defaultConfig()
        private var xposedActive: Boolean = false
        private var scopeSet: Set<String> = emptySet()

        fun submit(data: List<AppEntry>, cfg: AppConfig, active: Boolean, scope: Set<String>) {
            val oldItems = items
            val oldConfig = config
            val oldActive = xposedActive
            val oldScope = scopeSet
            items = data
            config = cfg
            xposedActive = active
            scopeSet = scope
            dispatchUpdatesFrom(oldItems)
        }

        private fun dispatchUpdatesFrom(oldItems: List<AppEntry>) {
            val callback = object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = oldItems.size
                override fun getNewListSize(): Int = items.size
                override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                    oldItems[oldItemPosition].packageName == items[newItemPosition].packageName
                override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    val o = oldItems[oldItemPosition]
                    val n = items[newItemPosition]
                    return o.label == n.label && o.isSystem == n.isSystem
                }
            }
            val result = DiffUtil.calculateDiff(callback)
            result.dispatchUpdatesTo(this)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val card = ThemeHelper.card(ctx, cornerDp = 16).apply {
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = ThemeHelper.dp(ctx, 8)
                }
            }
            val outer = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                val p = ThemeHelper.dp(ctx, 12)
                setPadding(p, p, p, p)
            }
            val row = ThemeHelper.row(ctx)
            val icon = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 40), ThemeHelper.dp(ctx, 40)).apply {
                    marginEnd = ThemeHelper.dp(ctx, 12)
                }
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = ThemeHelper.dp(ctx, 8)
                }
            }
            val title = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val pkg = ThemeHelper.monoText(ctx, "", 11f, ThemeHelper.muted(ctx)).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val badges = ThemeHelper.row(ctx).apply {
                setPadding(0, ThemeHelper.dp(ctx, 4), 0, 0)
            }
            textCol.addView(title)
            textCol.addView(pkg)
            textCol.addView(badges)

            val toggle = MaterialSwitch(ctx)
            row.addView(icon)
            row.addView(textCol)
            row.addView(toggle)
            outer.addView(row)

            // Inline Quick Actions Strip (visible only on enabled apps)
            val quickBar = ThemeHelper.row(ctx).apply {
                setPadding(0, ThemeHelper.dp(ctx, 8), 0, 0)
                visibility = View.GONE
            }
            val btnRestart = TextView(ctx).apply {
                text = "↻ Restart"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(ThemeHelper.dp(ctx, 10), ThemeHelper.dp(ctx, 5), ThemeHelper.dp(ctx, 10), ThemeHelper.dp(ctx, 5))
            }
            val btnLaunch = TextView(ctx).apply {
                text = "▶ Launch"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(ThemeHelper.dp(ctx, 10), ThemeHelper.dp(ctx, 5), ThemeHelper.dp(ctx, 10), ThemeHelper.dp(ctx, 5))
            }
            quickBar.addView(btnRestart, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ThemeHelper.dp(ctx, 8) })
            quickBar.addView(btnLaunch)
            outer.addView(quickBar)

            card.addView(outer)
            return Holder(card, icon, title, pkg, badges, toggle, quickBar, btnRestart, btnLaunch)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val ctx = holder.itemView.context
            val entry = items[position]
            val enabled = config.targetPackages.contains(entry.packageName)
            val light = ThemeHelper.isLight(config)

            holder.icon.setImageDrawable(getCachedIcon(ctx, entry.packageName))
            holder.title.text = entry.label
            holder.title.setTextColor(ThemeHelper.onSurface(ctx))
            holder.pkg.text = entry.packageName

            holder.badges.removeAllViews()
            if (enabled) {
                if (xposedActive) {
                    val inScope = scopeSet.contains(entry.packageName)
                    holder.badges.addView(
                        ThemeHelper.pill(
                            ctx,
                            if (inScope) "SCOPE OK" else "NO SCOPE",
                            if (inScope) StatusTone.OK else StatusTone.WARN,
                            light
                        )
                    )
                    holder.badges.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
                    })
                }
                val profId = config.appProfileMap[entry.packageName]
                val profName = if (profId != null && profId != SpoofProfile.GLOBAL_ID) {
                    config.profileById(profId).name
                } else {
                    "Global"
                }
                holder.badges.addView(
                    ThemeHelper.pill(
                        ctx,
                        profName,
                        if (profId != null && profId != SpoofProfile.GLOBAL_ID) StatusTone.OK else StatusTone.IDLE,
                        light
                    )
                )
            } else if (entry.isSystem) {
                holder.badges.addView(ThemeHelper.pill(ctx, "SYSTEM", StatusTone.IDLE, light))
            }
            holder.badges.visibility = if (holder.badges.childCount > 0) View.VISIBLE else View.GONE

            // Inline Quick Actions for enabled apps
            if (enabled) {
                holder.quickBar.visibility = View.VISIBLE
                holder.btnRestart.setTextColor(ThemeHelper.onSecondaryContainer(ctx))
                holder.btnRestart.background = ThemeHelper.roundedBg(
                    ThemeHelper.secondaryContainer(ctx),
                    ThemeHelper.dp(ctx, 999).toFloat()
                )
                holder.btnRestart.text = if (config.rootForceStopEnabled) "↻ Force-Stop" else "⚙ App Info"
                holder.btnRestart.setOnClickListener {
                    ThemeHelper.haptic(it)
                    if (config.rootForceStopEnabled) {
                        forceStopWithRoot(ctx, entry.packageName)
                    } else {
                        openAppInfo(ctx, entry.packageName)
                    }
                }
                holder.btnLaunch.setTextColor(ThemeHelper.onPrimaryContainer(ctx))
                holder.btnLaunch.background = ThemeHelper.roundedBg(
                    ThemeHelper.primaryContainer(ctx),
                    ThemeHelper.dp(ctx, 999).toFloat()
                )
                holder.btnLaunch.setOnClickListener {
                    ThemeHelper.haptic(it)
                    launchPackage(ctx, entry.packageName)
                }
            } else {
                holder.quickBar.visibility = View.GONE
            }

            holder.toggle.setOnCheckedChangeListener(null)
            holder.toggle.isChecked = enabled
            holder.toggle.setOnCheckedChangeListener { btn, checked ->
                val pkgName = entry.packageName
                btn.post {
                    if (!isAdded) return@post
                    val act = activity as? MainActivity ?: return@post
                    act.mutateDraft { c ->
                        val next = c.targetPackages.toMutableSet()
                        if (checked) next.add(pkgName) else next.remove(pkgName)
                        c.copy(targetPackages = next)
                    }
                }
            }

            holder.itemView.setOnClickListener {
                ThemeHelper.haptic(it)
                showAppSheet(entry)
            }
        }

        inner class Holder(
            view: View,
            val icon: ImageView,
            val title: TextView,
            val pkg: TextView,
            val badges: LinearLayout,
            val toggle: MaterialSwitch,
            val quickBar: LinearLayout,
            val btnRestart: TextView,
            val btnLaunch: TextView
        ) : RecyclerView.ViewHolder(view)
    }

    companion object {
        private val SAFE_PKG_REGEX = Regex("^[a-zA-Z0-9._]+$")
    }
}
