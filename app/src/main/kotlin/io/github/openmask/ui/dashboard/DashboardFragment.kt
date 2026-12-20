package io.github.openmask.ui.dashboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import io.github.openmask.App
import io.github.openmask.R
import io.github.openmask.core.ConsistencyGuard
import io.github.openmask.core.Randomizer
import io.github.openmask.model.CountryProfiles
import io.github.openmask.model.DeviceProfiles
import io.github.openmask.model.FieldKey
import io.github.openmask.ui.ConfigAware
import io.github.openmask.ui.MainActivity
import io.github.openmask.ui.theme.ConsistencyGaugeView
import io.github.openmask.ui.theme.StatusTone
import io.github.openmask.ui.theme.ThemeHelper

class DashboardFragment : Fragment(), ConfigAware {

    private lateinit var content: LinearLayout
    private var lastAnimatedRandTs: Long = 0L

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

    override fun onStateUpdated() {
        if (isAdded && ::content.isInitialized) render()
    }

    private fun render() {
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val cfg = act.draftConfig
        val profile = act.activeProfile()
        val light = ThemeHelper.isLight(cfg)
        val compact = cfg.compactMode
        val pad = if (compact) 12 else 16
        val device = DeviceProfiles.byId(profile.deviceId)
        val country = CountryProfiles.byIsoAndOperator(
            profile.countryIso,
            profile.valueOf(FieldKey.OPERATOR_NAME)
        )
        val masked = cfg.privacyMask
        val preview = ThemeHelper.previewFor(cfg.themeMode)
        val shouldScramble = act.lastRandomizeAt > lastAnimatedRandTs &&
            (System.currentTimeMillis() - act.lastRandomizeAt) < 1200L
        if (shouldScramble) lastAnimatedRandTs = act.lastRandomizeAt

        content.setPadding(
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad)
        )
        content.removeAllViews()

        // Header bar
        val header = ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 2), 0, ThemeHelper.dp(ctx, if (compact) 10 else 14))
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "OpenDeviceMask"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        titleCol.addView(TextView(ctx).apply {
            text = "${profile.name} • ${cfg.themeMode.label}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
            setTextColor(ThemeHelper.muted(ctx))
        })
        header.addView(titleCol)

        header.addView(
            ThemeHelper.iconButton(
                ctx,
                if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye,
                "Toggle ID privacy mask"
            ) {
                act.saveAndApplyImmediate({ it.copy(privacyMask = !it.privacyMask) })
            }
        )
        header.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 8), 1)
        })
        header.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_dice,
                "Randomize unpinned fields",
                tint = ThemeHelper.secondary(ctx)
            ) { act.randomizeWithUndo() }
        )
        content.addView(header)

        // Royal Gradient Hero Status Card with Pulsing Dot & Animated Canvas Consistency Ring Gauge
        val xposedActive = App.xposedService != null
        val xposedScope = App.getActiveScope()
        val missingInScope = if (xposedActive) {
            cfg.targetPackages.filterNot { xposedScope.contains(it) }
        } else {
            emptyList()
        }
        val hero = when {
            !xposedActive -> HeroState(
                StatusTone.ERR,
                "INACTIVE",
                "Framework not connected",
                "Enable OpenDeviceMask in LSPosed or Vector, then tick target apps there & in Apps."
            )
            missingInScope.isNotEmpty() -> HeroState(
                StatusTone.WARN,
                "SCOPE GAP",
                "${missingInScope.size} app(s) missing scope",
                "Connected: ${App.getFrameworkSummary()}. Tick missing apps in LSPosed/Vector."
            )
            cfg.targetPackages.isEmpty() -> HeroState(
                StatusTone.IDLE,
                "STANDBY",
                App.getFrameworkSummary(),
                "Module is active. Pick a target app in Apps to begin spoofing."
            )
            else -> HeroState(
                StatusTone.OK,
                "ACTIVE",
                App.getFrameworkSummary(),
                "${cfg.targetPackages.size} target app(s) • ${profile.enabledFields.size}/${FieldKey.entries.size} hooks ON"
            )
        }
        val (heroFg, _) = ThemeHelper.statusColors(ctx, hero.tone, light)
        val score = ConsistencyGuard.scorePercent(profile)
        val scoreColor = when {
            score >= 95 -> ThemeHelper.statusColors(ctx, StatusTone.OK, light).first
            score >= 70 -> ThemeHelper.statusColors(ctx, StatusTone.WARN, light).first
            else -> ThemeHelper.statusColors(ctx, StatusTone.ERR, light).first
        }

        val heroWrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeHelper.heroGradientBg(ctx, cfg, hero.tone)
            val p = ThemeHelper.dp(ctx, if (compact) 14 else 16)
            setPadding(p, p, p, p)
            isClickable = true
            isFocusable = true
            ThemeHelper.attachSpringPress(this)
            setOnClickListener {
                ThemeHelper.haptic(it)
                act.openTab(
                    if (missingInScope.isNotEmpty() || cfg.targetPackages.isEmpty()) {
                        R.id.nav_apps
                    } else {
                        R.id.nav_tools
                    }
                )
            }
        }
        if (shouldScramble) ThemeHelper.playSheenFlash(heroWrap)

        // Metallic gradient top bar
        heroWrap.addView(View(ctx).apply {
            background = ThemeHelper.gradientBg(
                intArrayOf(preview.gradStart, preview.gradEnd),
                ThemeHelper.dp(ctx, 999).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 54), ThemeHelper.dp(ctx, 4)).apply {
                bottomMargin = ThemeHelper.dp(ctx, 12)
            }
        })

        val heroMainRow = ThemeHelper.row(ctx)
        val heroLeft = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 12)
            }
        }
        val statusRow = ThemeHelper.row(ctx)
        val pulseDot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(heroFg)
            }
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 8), ThemeHelper.dp(ctx, 8)).apply {
                marginEnd = ThemeHelper.dp(ctx, 7)
            }
        }
        ThemeHelper.pulseDot(pulseDot)
        statusRow.addView(pulseDot)
        statusRow.addView(ThemeHelper.pill(ctx, hero.badge, hero.tone, light))
        heroLeft.addView(statusRow)

        heroLeft.addView(TextView(ctx).apply {
            text = hero.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, ThemeHelper.dp(ctx, 10), 0, ThemeHelper.dp(ctx, 3))
        })
        heroLeft.addView(TextView(ctx).apply {
            text = hero.subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(ThemeHelper.muted(ctx))
        })
        heroMainRow.addView(heroLeft)

        // Animated Canvas Circular Consistency Ring Gauge
        val gaugeSize = ThemeHelper.dp(ctx, if (compact) 68 else 76)
        val gauge = ConsistencyGaugeView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(gaugeSize, gaugeSize)
            val track = Color.argb(if (light) 35 else 42, Color.red(ThemeHelper.onSurface(ctx)), Color.green(ThemeHelper.onSurface(ctx)), Color.blue(ThemeHelper.onSurface(ctx)))
            setGauge(score, scoreColor, ThemeHelper.onSurface(ctx), ThemeHelper.muted(ctx), track, animate = true)
        }
        heroMainRow.addView(gauge)
        heroWrap.addView(heroMainRow)
        content.addView(heroWrap, ThemeHelper.cardParams(ctx, 12))

        // Dismissible 3-Step First-Launch Setup Card (auto-hides once fully active)
        val fullyReady = xposedActive && cfg.targetPackages.isNotEmpty() && missingInScope.isEmpty()
        if (!fullyReady && !cfg.setupDismissed) {
            val setupCard = ThemeHelper.card(ctx, cornerDp = 18)
            val sCol = ThemeHelper.column(ctx, 14)
            val sHead = ThemeHelper.row(ctx)
            sHead.addView(ThemeHelper.sectionLabel(ctx, "Quick Setup Checklist"))
            sHead.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            sHead.addView(TextView(ctx).apply {
                text = "Dismiss"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(ThemeHelper.muted(ctx))
                setOnClickListener {
                    act.saveAndApplyImmediate({ it.copy(setupDismissed = true) })
                }
            })
            sCol.addView(sHead)
            sCol.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, ThemeHelper.dp(ctx, 6)) })
            sCol.addView(buildStepLine(ctx, xposedActive, "1. Enable OpenDeviceMask in LSPosed / Vector", light))
            sCol.addView(buildStepLine(ctx, true, "2. Choose a Device preset & Royal theme", light))
            sCol.addView(buildStepLine(ctx, cfg.targetPackages.isNotEmpty() && missingInScope.isEmpty(), "3. Select target app(s) in both Apps tab & LSPosed", light))
            setupCard.addView(sCol)
            content.addView(setupCard, ThemeHelper.cardParams(ctx, 12))
        }

        // One-Tap "Fresh Identity" Royal Gradient Hero CTA
        val freshCta = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = ThemeHelper.royalCtaBg(ctx, cfg.themeMode)
            val vp = ThemeHelper.dp(ctx, if (compact) 11 else 13)
            setPadding(ThemeHelper.dp(ctx, 18), vp, ThemeHelper.dp(ctx, 18), vp)
            isClickable = true
            isFocusable = true
            ThemeHelper.attachSpringPress(this)
            setOnClickListener {
                ThemeHelper.haptic(it)
                act.freshIdentityOneTap()
            }
        }
        val ctaTextColor = if (light) Color.WHITE else ThemeHelper.onPrimary(ctx)
        freshCta.addView(TextView(ctx).apply {
            text = if (cfg.rootForceStopEnabled && cfg.targetPackages.isNotEmpty()) {
                "✦  Fresh Identity  •  Randomize, Sync & Restart"
            } else {
                "✦  Fresh Identity  •  Randomize, Sync & Save"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(ctaTextColor)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        content.addView(freshCta, ThemeHelper.cardParams(ctx, 12))

        // Consistency guard alert (shown only when mismatched/invalid values exist)
        val issues = ConsistencyGuard.inspect(profile)
        if (issues.isNotEmpty()) {
            val hasErr = issues.any { it.isError }
            val tone = if (hasErr) StatusTone.ERR else StatusTone.WARN
            val (fg, bg) = ThemeHelper.statusColors(ctx, tone, light)
            val warnCard = ThemeHelper.card(ctx, cornerDp = 18, strokeOverride = fg, bgOverride = bg)
            val warnRow = ThemeHelper.row(ctx).apply {
                val p = ThemeHelper.dp(ctx, 12)
                setPadding(p, p, p, p)
            }
            val warnCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = ThemeHelper.dp(ctx, 8)
                }
            }
            warnCol.addView(TextView(ctx).apply {
                text = "${issues.size} consistency issue(s)"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(fg)
                setTypeface(typeface, Typeface.BOLD)
            })
            warnCol.addView(TextView(ctx).apply {
                text = issues.first().message
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(ThemeHelper.muted(ctx))
            })
            warnRow.addView(warnCol)
            warnRow.addView(
                ThemeHelper.tonalButton(ctx, "Auto-Sync", R.drawable.ic_sync) {
                    act.mutateActiveProfile { ConsistencyGuard.autoSync(it) }
                }.apply { maxLines = 1 }
            )
            warnCard.addView(warnRow)
            content.addView(warnCard, ThemeHelper.cardParams(ctx, 12))
        }

        // 2-column telemetry tiles
        val tiles = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 12) }
        }
        val modelTile = buildTile(
            ctx,
            "DEVICE",
            device.label,
            "Android ${device.release} • ${device.chipsetFamily}"
        ) { act.openTab(R.id.nav_identity) }
        val countryTile = buildTile(
            ctx,
            "COUNTRY / SIM",
            "${country.flag} ${country.iso} • ${country.operatorName}",
            "${country.mcc}/${country.mnc} • ${country.salesCode}"
        ) { act.openTab(R.id.nav_identity) }
        tiles.addView(
            modelTile,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        tiles.addView(
            countryTile,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = ThemeHelper.dp(ctx, 6)
            }
        )
        content.addView(tiles)

        // Monospace ID snapshot card
        val idCard = ThemeHelper.card(ctx)
        val idInner = ThemeHelper.column(ctx, if (compact) 12 else 16)
        val idHeader = ThemeHelper.row(ctx)
        idHeader.addView(ThemeHelper.sectionLabel(ctx, "Identifier Snapshot"))
        idHeader.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        idHeader.addView(
            ThemeHelper.pill(
                ctx,
                if (masked) "MASKED" else "VISIBLE",
                if (masked) StatusTone.IDLE else StatusTone.WARN,
                light
            )
        )
        idInner.addView(idHeader)
        idInner.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(1, ThemeHelper.dp(ctx, 6))
        })

        val snapshotKeys = listOf(
            FieldKey.IMEI,
            FieldKey.EID,
            FieldKey.SERIAL,
            FieldKey.WIFI_MAC,
            FieldKey.ANDROID_ID,
            FieldKey.PHONE_NUMBER
        )
        snapshotKeys.forEachIndexed { idx, key ->
            val rawVal = profile.valueOf(key)
            val enabled = profile.isEnabled(key)
            val displayVal = when {
                rawVal.isEmpty() -> "—"
                masked -> Randomizer.maskValue(rawVal, key)
                else -> rawVal
            }
            val row = ThemeHelper.row(ctx).apply {
                val vp = ThemeHelper.dp(ctx, if (compact) 5 else 7)
                setPadding(0, vp, 0, vp)
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val labelRow = ThemeHelper.row(ctx)
            labelRow.addView(TextView(ctx).apply {
                text = key.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(ThemeHelper.muted(ctx))
                setTypeface(typeface, Typeface.BOLD)
            })
            val badge = badgeFor(key, rawVal, enabled)
            if (badge != null) {
                labelRow.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
                })
                labelRow.addView(ThemeHelper.pill(ctx, badge.first, badge.second, light))
            }
            textCol.addView(labelRow)
            val valueView = ThemeHelper.monoText(
                ctx,
                displayVal,
                sizeSp = 12.5f,
                textColor = if (enabled) ThemeHelper.onSurface(ctx) else ThemeHelper.muted(ctx)
            ).apply {
                maxLines = 1
                setPadding(0, ThemeHelper.dp(ctx, 2), ThemeHelper.dp(ctx, 8), 0)
            }
            if (shouldScramble && enabled && !profile.isPinned(key) && rawVal.isNotEmpty()) {
                ThemeHelper.scrambleText(valueView, displayVal)
            }
            textCol.addView(valueView)
            row.addView(textCol)
            row.addView(
                ThemeHelper.iconButton(
                    ctx,
                    R.drawable.ic_copy,
                    "Copy ${key.label}",
                    tint = ThemeHelper.muted(ctx),
                    sizeDp = 34
                ) {
                    if (rawVal.isNotEmpty()) {
                        ThemeHelper.copyToClipboard(ctx, key.label, rawVal)
                    }
                }
            )
            idInner.addView(row)
            if (idx < snapshotKeys.lastIndex) {
                idInner.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        ThemeHelper.dp(ctx, 1)
                    )
                    setBackgroundColor(ThemeHelper.outline(ctx))
                })
            }
        }
        idCard.addView(idInner)
        content.addView(idCard, ThemeHelper.cardParams(ctx, 12))

        // Action button row
        val actions = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 14) }
        }
        actions.addView(
            ThemeHelper.tonalButton(ctx, "Random", R.drawable.ic_dice) {
                act.randomizeWithUndo()
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        actions.addView(
            ThemeHelper.primaryButton(ctx, "Save", R.drawable.ic_check) {
                act.saveDraft()
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = ThemeHelper.dp(ctx, 6)
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        )
        actions.addView(
            ThemeHelper.outlinedButton(ctx, "Apps") {
                act.openTab(R.id.nav_apps)
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        content.addView(actions)

        // Pinned Favorite Presets strip
        val quickHeader = ThemeHelper.row(ctx).apply {
            setPadding(ThemeHelper.dp(ctx, 2), 0, 0, ThemeHelper.dp(ctx, 8))
        }
        quickHeader.addView(ThemeHelper.sectionLabel(ctx, "★ Favorite Presets"))
        quickHeader.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        quickHeader.addView(TextView(ctx).apply {
            text = "All ${DeviceProfiles.all.size} →"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.primary(ctx))
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { act.openTab(R.id.nav_identity) }
        })
        content.addView(quickHeader)

        val favDevices = cfg.favoriteDeviceIds
            .mapNotNull { id -> DeviceProfiles.all.firstOrNull { it.id == id } }
            .ifEmpty { DeviceProfiles.all.take(8) }

        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 16) }
        }
        val chipGroup = ChipGroup(ctx).apply {
            isSingleLine = true
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 8)
        }
        favDevices.forEach { preset ->
            val selected = preset.id == profile.deviceId
            val chip = Chip(ctx).apply {
                text = preset.label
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
                    act.recordRecentDevice(preset.id)
                    act.mutateActiveProfile { current ->
                        Randomizer.applyDevicePreset(current, preset)
                    }
                }
            }
            chipGroup.addView(chip)
        }
        hScroll.addView(chipGroup)
        content.addView(hScroll)
    }

    private fun buildStepLine(ctx: Context, done: Boolean, label: String, light: Boolean): LinearLayout =
        ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 3), 0, ThemeHelper.dp(ctx, 3))
            val (okFg, _) = ThemeHelper.statusColors(ctx, StatusTone.OK, light)
            addView(TextView(ctx).apply {
                text = if (done) "✓" else "○"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(if (done) okFg else ThemeHelper.muted(ctx))
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, 0, ThemeHelper.dp(ctx, 8), 0)
            })
            addView(TextView(ctx).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(if (done) ThemeHelper.muted(ctx) else ThemeHelper.onSurface(ctx))
            })
        }

    private fun buildTile(
        ctx: Context,
        label: String,
        value: String,
        subtitle: String,
        onClick: () -> Unit
    ): MaterialCardView {
        val card = ThemeHelper.card(ctx, cornerDp = 18)
        ThemeHelper.attachSpringPress(card)
        val col = ThemeHelper.column(ctx, 14)
        col.addView(ThemeHelper.sectionLabel(ctx, label))
        col.addView(TextView(ctx).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 2))
        })
        col.addView(TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            maxLines = 1
        })
        card.addView(col)
        card.setOnClickListener {
            ThemeHelper.haptic(it)
            onClick()
        }
        return card
    }

    private fun badgeFor(key: FieldKey, value: String, enabled: Boolean): Pair<String, StatusTone>? {
        if (!enabled) return "OFF" to StatusTone.IDLE
        return when (key) {
            FieldKey.IMEI -> if (Randomizer.isValidImei(value)) "LUHN OK" to StatusTone.OK else "INVALID" to StatusTone.ERR
            FieldKey.EID -> if (Randomizer.isValidEid(value)) "LUHN OK" to StatusTone.OK else "INVALID" to StatusTone.ERR
            FieldKey.WIFI_MAC -> if (Randomizer.isValidMac(value)) "VALID" to StatusTone.OK else "FORMAT" to StatusTone.ERR
            FieldKey.ANDROID_ID -> if (Randomizer.isValidAndroidId(value)) "HEX OK" to StatusTone.OK else "FORMAT" to StatusTone.ERR
            else -> null
        }
    }

    private data class HeroState(
        val tone: StatusTone,
        val badge: String,
        val title: String,
        val subtitle: String
    )
}
