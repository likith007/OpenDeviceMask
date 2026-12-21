package io.github.likith007.opendevicemask.ui.identity

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.likith007.opendevicemask.R
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.ConsistencyGuard
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.model.CountryProfile
import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfile
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldGroup
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile
import io.github.likith007.opendevicemask.ui.ConfigAware
import io.github.likith007.opendevicemask.ui.MainActivity
import io.github.likith007.opendevicemask.ui.theme.StatusTone
import io.github.likith007.opendevicemask.ui.theme.ThemeHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class IdentityFragment : Fragment(), ConfigAware {

    private data class ComboTemplate(
        val title: String,
        val subtitle: String,
        val deviceId: String,
        val countryIso: String,
        val operatorName: String
    )

    private val comboTemplates = listOf(
        ComboTemplate("🇮🇳 India 5G Flagship", "POCO F7 Ultra • Jio 5G", "poco_f7_ultra", "IN", "Jio 4G"),
        ComboTemplate("🇮🇳 India Pro", "POCO X7 Pro • Airtel", "poco_x7_pro", "IN", "airtel"),
        ComboTemplate("🇺🇸 US Flagship", "Pixel 10 Pro XL • T-Mobile", "pixel_10_pro_xl", "US", "T-Mobile"),
        ComboTemplate("🇩🇪 EU Ultra", "Galaxy S26 Ultra • Telekom", "s26_ultra", "DE", "Telekom.de"),
        ComboTemplate("🇬🇧 UK Pro", "OnePlus 15 • EE", "oneplus_15", "GB", "EE")
    )

    private lateinit var scrollView: NestedScrollView
    private lateinit var content: LinearLayout
    private lateinit var groupsContainer: LinearLayout
    private val expandedGroups = mutableSetOf(FieldGroup.SIM_ESIM)
    private var fieldFilterQuery: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        scrollView = NestedScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
        }
        content = ThemeHelper.column(ctx, 16)
        scrollView.addView(content)
        render()
        return scrollView
    }

    override fun onStateUpdated() {
        if (isAdded && ::content.isInitialized) render()
    }

    private fun render() {
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val cfg = act.draftConfig
        val profile = act.activeProfile()
        val savedProfile = act.savedActiveProfile()
        val light = ThemeHelper.isLight(cfg)
        val compact = cfg.compactMode
        val pad = if (compact) 12 else 16
        val device = DeviceProfiles.byId(profile.deviceId)
        val country = CountryProfiles.byIsoAndOperator(
            profile.countryIso,
            profile.valueOf(FieldKey.OPERATOR_NAME)
        )
        val masked = cfg.privacyMask
        val prevScroll = if (::scrollView.isInitialized) scrollView.scrollY else 0

        content.setPadding(
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad),
            ThemeHelper.dp(ctx, pad)
        )
        content.removeAllViews()

        // Header
        val header = ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 4), 0, ThemeHelper.dp(ctx, 12))
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "Identity"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        titleCol.addView(TextView(ctx).apply {
            text = "${profile.enabledFields.size}/${FieldKey.entries.size} enabled • ${profile.pinnedFields.size} pinned"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(ThemeHelper.muted(ctx))
        })
        header.addView(titleCol)
        header.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_sync,
                "Identity History (Last 5)",
                tint = ThemeHelper.primary(ctx)
            ) { showHistorySheet(act, light) }
        )
        header.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
        })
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
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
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

        // Profile context switcher strip
        content.addView(
            ThemeHelper.sectionLabel(ctx, "Active Profile").apply {
                setPadding(ThemeHelper.dp(ctx, 2), 0, 0, ThemeHelper.dp(ctx, 6))
            }
        )
        val profileScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 10) }
        }
        val profileChips = ChipGroup(ctx).apply {
            isSingleLine = true
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 8)
        }
        cfg.allProfiles().forEach { p ->
            val selected = p.id == profile.id
            val chip = styleChip(ctx, p.name, selected) {
                act.activeProfileId = p.id
                act.notifyAllTabs()
            }
            profileChips.addView(chip)
        }
        profileChips.addView(
            Chip(ctx).apply {
                text = "+ New"
                isCheckable = false
                isClickable = true
                chipStrokeWidth = ThemeHelper.dp(ctx, 1).toFloat()
                chipStrokeColor = ColorStateList.valueOf(ThemeHelper.secondary(ctx))
                chipBackgroundColor = ColorStateList.valueOf(ThemeHelper.secondaryContainer(ctx))
                setTextColor(ThemeHelper.onSecondaryContainer(ctx))
                setOnClickListener {
                    ThemeHelper.haptic(it)
                    showNewProfileDialog(act, profile, cloneValues = false)
                }
            }
        )
        profileScroll.addView(profileChips)
        content.addView(profileScroll)

        // Profile quick actions (Clone for all; Rename + Delete for custom)
        val manageRow = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 10) }
        }
        val assignedCount = if (profile.id == SpoofProfile.GLOBAL_ID) {
            cfg.targetPackages.count { !cfg.appProfileMap.containsKey(it) }
        } else {
            cfg.appProfileMap.values.count { it == profile.id }
        }
        manageRow.addView(TextView(ctx).apply {
            text = "$assignedCount app(s) using this profile"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        manageRow.addView(
            ThemeHelper.outlinedButton(ctx, "Clone") {
                showNewProfileDialog(act, profile, cloneValues = true)
            }.apply {
                minHeight = ThemeHelper.dp(ctx, 32)
                setPadding(ThemeHelper.dp(ctx, 12), 0, ThemeHelper.dp(ctx, 12), 0)
            }
        )
        if (profile.id != SpoofProfile.GLOBAL_ID) {
            manageRow.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
            })
            manageRow.addView(
                ThemeHelper.outlinedButton(ctx, "Rename") {
                    showRenameProfileDialog(act, profile)
                }.apply {
                    minHeight = ThemeHelper.dp(ctx, 32)
                    setPadding(ThemeHelper.dp(ctx, 12), 0, ThemeHelper.dp(ctx, 12), 0)
                }
            )
            manageRow.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
            })
            manageRow.addView(
                ThemeHelper.outlinedButton(ctx, "Delete") {
                    confirmDeleteProfile(act, profile)
                }.apply {
                    minHeight = ThemeHelper.dp(ctx, 32)
                    setPadding(ThemeHelper.dp(ctx, 12), 0, ThemeHelper.dp(ctx, 12), 0)
                }
            )
        }
        content.addView(manageRow)

        // One-Tap Royal Combo Templates Strip
        content.addView(
            ThemeHelper.sectionLabel(ctx, "One-Tap Combo Templates").apply {
                setPadding(ThemeHelper.dp(ctx, 2), 0, 0, ThemeHelper.dp(ctx, 6))
            }
        )
        val comboScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 12) }
        }
        val comboRow = ThemeHelper.row(ctx)
        comboTemplates.forEach { tmpl ->
            val card = ThemeHelper.card(ctx, elevated = true, cornerDp = 16).apply {
                ThemeHelper.attachSpringPress(this)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = ThemeHelper.dp(ctx, 8) }
                setOnClickListener {
                    ThemeHelper.haptic(it)
                    val d = DeviceProfiles.byId(tmpl.deviceId)
                    val c = CountryProfiles.byIsoAndOperator(tmpl.countryIso, tmpl.operatorName)
                    ConfigStore.pushHistory(ctx, "Before Template • ${profile.name}", profile)
                    act.recordRecentDevice(d.id)
                    act.mutateActiveProfile { cur ->
                        val step1 = Randomizer.applyDevicePreset(cur, d)
                        val step2 = Randomizer.applyCountryPreset(step1, c)
                        ConsistencyGuard.autoSync(step2)
                    }
                }
            }
            val inner = ThemeHelper.column(ctx, 11)
            inner.addView(TextView(ctx).apply {
                text = tmpl.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(ThemeHelper.onSurface(ctx))
                setTypeface(typeface, Typeface.BOLD)
            })
            inner.addView(TextView(ctx).apply {
                text = tmpl.subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f)
                setTextColor(ThemeHelper.muted(ctx))
                setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
            })
            card.addView(inner)
            comboRow.addView(card)
        }
        comboScroll.addView(comboRow)
        content.addView(comboScroll)

        // Device & Country preset picker cards
        val devCard = buildPresetCard(
            ctx,
            "DEVICE PRESET • ${DeviceProfiles.all.size} AVAILABLE",
            device.label,
            "${device.brand} ${device.model} • ${device.socModel} • Android ${device.release}",
            if (device.supportsEsim) "eSIM" else "pSIM",
            if (device.supportsEsim) StatusTone.OK else StatusTone.IDLE,
            light
        ) { showDevicePicker(act, profile, light) }
        content.addView(devCard, ThemeHelper.cardParams(ctx, 10))

        val ctryCard = buildPresetCard(
            ctx,
            "COUNTRY & CARRIER • ${CountryProfiles.all.size} PRESETS",
            "${country.flag} ${country.name}",
            "CSC ${country.salesCode} • MCC/MNC ${country.mcc}/${country.mnc} • ${country.timezone}",
            country.iso,
            StatusTone.IDLE,
            light
        ) { showCountryPicker(act, profile, light) }
        content.addView(ctryCard, ThemeHelper.cardParams(ctx, 12))

        // Consistency Guard banner
        val issues = ConsistencyGuard.inspect(profile)
        if (issues.isNotEmpty()) {
            val hasErr = issues.any { it.isError }
            val tone = if (hasErr) StatusTone.ERR else StatusTone.WARN
            val (fg, bg) = ThemeHelper.statusColors(ctx, tone, light)
            val guardCard = ThemeHelper.card(ctx, cornerDp = 16, strokeOverride = fg, bgOverride = bg)
            val guardCol = ThemeHelper.column(ctx, 12)
            val guardTop = ThemeHelper.row(ctx)
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = ThemeHelper.dp(ctx, 8)
                }
            }
            textCol.addView(TextView(ctx).apply {
                text = "Consistency Guard • ${issues.size} issue(s)"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(fg)
                setTypeface(typeface, Typeface.BOLD)
            })
            textCol.addView(TextView(ctx).apply {
                text = issues.take(2).joinToString("\n") { "• ${it.message}" } +
                    if (issues.size > 2) "\n• +${issues.size - 2} more" else ""
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(ThemeHelper.muted(ctx))
                setPadding(0, ThemeHelper.dp(ctx, 4), 0, 0)
            })
            guardTop.addView(textCol)
            guardTop.addView(
                ThemeHelper.tonalButton(ctx, "Auto-Sync", R.drawable.ic_sync) {
                    act.mutateActiveProfile { ConsistencyGuard.autoSync(it) }
                }.apply { maxLines = 1 }
            )
            guardCol.addView(guardTop)
            guardCard.addView(guardCol)
            content.addView(guardCard, ThemeHelper.cardParams(ctx, 14))
        } else {
            val okRow = ThemeHelper.row(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = ThemeHelper.dp(ctx, 12) }
            }
            okRow.addView(ThemeHelper.pill(ctx, "100% CONSISTENT", StatusTone.OK, light))
            okRow.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 8), 1)
            })
            okRow.addView(TextView(ctx).apply {
                text = "Device, patch, CSC, carrier & IDs match."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(ThemeHelper.muted(ctx))
            })
            content.addView(okRow)
        }

        // Quick Field Filter Bar + Expand/Collapse All button
        val filterBar = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 12) }
        }
        val filterInput = buildSearchInput(ctx, "Filter fields (imei, csc, mac, patch, drm)").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
            setText(fieldFilterQuery)
            setSelection(text.length)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    fieldFilterQuery = s?.toString().orEmpty()
                    renderFieldGroups(ctx, act, profile, savedProfile, device, country, masked, light)
                }
            })
        }
        val allExpanded = expandedGroups.size == FieldGroup.entries.size
        val toggleAllBtn = ThemeHelper.outlinedButton(ctx, if (allExpanded) "Collapse" else "Expand") {
            TransitionManager.beginDelayedTransition(content)
            if (expandedGroups.size == FieldGroup.entries.size) {
                expandedGroups.clear()
            } else {
                expandedGroups.addAll(FieldGroup.entries)
            }
            render()
        }.apply {
            minHeight = ThemeHelper.dp(ctx, 40)
            setPadding(ThemeHelper.dp(ctx, 12), 0, ThemeHelper.dp(ctx, 12), 0)
        }
        filterBar.addView(filterInput)
        filterBar.addView(toggleAllBtn)
        content.addView(filterBar)

        groupsContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        content.addView(groupsContainer)
        renderFieldGroups(ctx, act, profile, savedProfile, device, country, masked, light)

        content.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(1, ThemeHelper.dp(ctx, 12))
        })

        if (prevScroll > 0) {
            scrollView.post { scrollView.scrollTo(0, prevScroll) }
        }
    }

    private fun renderFieldGroups(
        ctx: Context,
        act: MainActivity,
        profile: SpoofProfile,
        savedProfile: SpoofProfile,
        device: DeviceProfile,
        country: CountryProfile,
        masked: Boolean,
        light: Boolean
    ) {
        if (!::groupsContainer.isInitialized) return
        groupsContainer.removeAllViews()
        val q = fieldFilterQuery.trim().lowercase()
        var shownGroups = 0
        FieldGroup.entries.forEach { group ->
            val allKeys = FieldKey.byGroup(group)
            val filteredKeys = if (q.isEmpty()) {
                allKeys
            } else {
                allKeys.filter { k ->
                    k.label.lowercase().contains(q) ||
                        k.propertyHint.lowercase().contains(q) ||
                        profile.valueOf(k).lowercase().contains(q)
                }
            }
            if (filteredKeys.isEmpty()) return@forEach
            shownGroups++
            groupsContainer.addView(
                buildGroupCard(ctx, act, profile, savedProfile, device, country, group, filteredKeys, q.isNotEmpty(), masked, light),
                ThemeHelper.cardParams(ctx, 12)
            )
        }
        if (shownGroups == 0) {
            groupsContainer.addView(TextView(ctx).apply {
                text = "No fields match \"$fieldFilterQuery\"."
                setTextColor(ThemeHelper.muted(ctx))
                gravity = Gravity.CENTER
                setPadding(0, ThemeHelper.dp(ctx, 20), 0, ThemeHelper.dp(ctx, 20))
            })
        }
    }

    private fun buildPresetCard(
        ctx: Context,
        label: String,
        title: String,
        subtitle: String,
        pillText: String,
        pillTone: StatusTone,
        light: Boolean,
        onClick: () -> Unit
    ) = ThemeHelper.card(ctx, cornerDp = 18).apply {
        ThemeHelper.attachSpringPress(this)
        val inner = ThemeHelper.column(ctx, 14)
        val top = ThemeHelper.row(ctx)
        top.addView(ThemeHelper.sectionLabel(ctx, label))
        top.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        top.addView(ThemeHelper.pill(ctx, pillText, pillTone, light))
        inner.addView(top)

        val mid = ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, 0)
        }
        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
        }
        textCol.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        textCol.addView(TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
        })
        mid.addView(textCol)
        mid.addView(TextView(ctx).apply {
            text = "Change"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(ThemeHelper.primary(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        inner.addView(mid)
        addView(inner)
        setOnClickListener {
            ThemeHelper.haptic(it)
            onClick()
        }
    }

    private fun buildGroupCard(
        ctx: Context,
        act: MainActivity,
        profile: SpoofProfile,
        savedProfile: SpoofProfile,
        device: DeviceProfile,
        country: CountryProfile,
        group: FieldGroup,
        keys: List<FieldKey>,
        forceExpand: Boolean,
        masked: Boolean,
        light: Boolean
    ) = ThemeHelper.card(ctx, cornerDp = 20).apply {
        val allGroupKeys = FieldKey.byGroup(group)
        val enabledCount = allGroupKeys.count { profile.isEnabled(it) }
        val groupModified = allGroupKeys.any {
            profile.valueOf(it) != savedProfile.valueOf(it) || profile.isEnabled(it) != savedProfile.isEnabled(it)
        }
        val expanded = forceExpand || expandedGroups.contains(group)
        val col = ThemeHelper.column(ctx, if (act.draftConfig.compactMode) 11 else 14)

        val header = ThemeHelper.row(ctx).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener {
                ThemeHelper.haptic(it)
                TransitionManager.beginDelayedTransition(groupsContainer)
                if (!expandedGroups.add(group)) expandedGroups.remove(group)
                render()
            }
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
        }
        val titleRow = ThemeHelper.row(ctx)
        if (groupModified) {
            titleRow.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ThemeHelper.primary(ctx))
                }
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 7), ThemeHelper.dp(ctx, 7)).apply {
                    marginEnd = ThemeHelper.dp(ctx, 6)
                }
            })
        }
        titleRow.addView(TextView(ctx).apply {
            text = group.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        titleRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 8), 1)
        })
        titleRow.addView(
            ThemeHelper.pill(
                ctx,
                "$enabledCount/${allGroupKeys.size}",
                if (enabledCount > 0) StatusTone.OK else StatusTone.IDLE,
                light
            )
        )
        titleCol.addView(titleRow)
        titleCol.addView(TextView(ctx).apply {
            text = group.subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
        })
        header.addView(titleCol)

        val groupSwitch = MaterialSwitch(ctx).apply {
            isChecked = enabledCount == allGroupKeys.size
            contentDescription = "Toggle all ${group.title} fields"
            setOnCheckedChangeListener { _, checked ->
                act.mutateActiveProfile { p ->
                    val next = p.enabledFields.toMutableSet()
                    if (checked) next.addAll(allGroupKeys) else next.removeAll(allGroupKeys.toSet())
                    p.copy(enabledFields = next)
                }
            }
        }
        header.addView(groupSwitch)

        header.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
        })
        header.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_expand,
                if (expanded) "Collapse" else "Expand",
                tint = ThemeHelper.muted(ctx),
                sizeDp = 32
            ) {
                TransitionManager.beginDelayedTransition(groupsContainer)
                if (!expandedGroups.add(group)) expandedGroups.remove(group)
                render()
            }.apply {
                rotation = if (expanded) 0f else 180f
            }
        )
        col.addView(header)

        if (expanded) {
            col.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    ThemeHelper.dp(ctx, 1)
                ).apply { topMargin = ThemeHelper.dp(ctx, 10) }
                setBackgroundColor(ThemeHelper.outline(ctx))
            })

            keys.forEachIndexed { idx, key ->
                col.addView(buildFieldRow(ctx, act, profile, savedProfile, device, country, key, masked, light))
                if (idx < keys.lastIndex) {
                    col.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            ThemeHelper.dp(ctx, 1)
                        )
                        setBackgroundColor(ThemeHelper.outline(ctx))
                    })
                }
            }
        }

        addView(col)
    }

    private fun buildFieldRow(
        ctx: Context,
        act: MainActivity,
        profile: SpoofProfile,
        savedProfile: SpoofProfile,
        device: DeviceProfile,
        country: CountryProfile,
        key: FieldKey,
        masked: Boolean,
        light: Boolean
    ): LinearLayout {
        val rawVal = profile.valueOf(key)
        val enabled = profile.isEnabled(key)
        val pinned = profile.isPinned(key)
        val modified = rawVal != savedProfile.valueOf(key) || enabled != savedProfile.isEnabled(key)
        val displayVal = when {
            rawVal.isEmpty() -> "— (empty)"
            masked && key.isSensitive -> Randomizer.maskValue(rawVal, key)
            else -> rawVal
        }

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val vp = ThemeHelper.dp(ctx, if (act.draftConfig.compactMode) 7 else 10)
            setPadding(0, vp, 0, vp)
        }

        val top = ThemeHelper.row(ctx)
        val labelWrap = ThemeHelper.row(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
        }
        if (modified) {
            labelWrap.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ThemeHelper.primary(ctx))
                }
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), ThemeHelper.dp(ctx, 6)).apply {
                    marginEnd = ThemeHelper.dp(ctx, 6)
                }
            })
        }
        labelWrap.addView(TextView(ctx).apply {
            text = key.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(if (enabled) ThemeHelper.onSurface(ctx) else ThemeHelper.muted(ctx))
            setTypeface(typeface, Typeface.BOLD)
        })
        if (enabled) {
            validationBadge(key, rawVal)?.let { (label, tone) ->
                labelWrap.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
                })
                labelWrap.addView(ThemeHelper.pill(ctx, label, tone, light))
            }
        }
        if (pinned) {
            labelWrap.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
            })
            labelWrap.addView(ThemeHelper.pill(ctx, "PIN", StatusTone.IDLE, light))
        }
        top.addView(labelWrap)

        val fieldSwitch = MaterialSwitch(ctx).apply {
            isChecked = enabled
            contentDescription = "Toggle ${key.label}"
            setOnCheckedChangeListener { _, checked ->
                act.mutateActiveProfile { p ->
                    val next = p.enabledFields.toMutableSet()
                    if (checked) next.add(key) else next.remove(key)
                    p.copy(enabledFields = next)
                }
            }
        }
        top.addView(fieldSwitch)
        container.addView(top)

        val valueBox = ThemeHelper.card(ctx, elevated = true, cornerDp = 12).apply {
            ThemeHelper.attachSpringPress(this)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = ThemeHelper.dp(ctx, 4)
                bottomMargin = ThemeHelper.dp(ctx, 6)
            }
            setOnClickListener {
                ThemeHelper.haptic(it)
                showEditFieldSheet(act, profile, device, country, key)
            }
        }
        valueBox.addView(
            ThemeHelper.monoText(
                ctx,
                displayVal,
                sizeSp = 12.2f,
                textColor = if (enabled) ThemeHelper.onSurface(ctx) else ThemeHelper.muted(ctx)
            ).apply {
                val h = ThemeHelper.dp(ctx, 10)
                val v = ThemeHelper.dp(ctx, 8)
                setPadding(h, v, h, v)
                maxLines = 3
            }
        )
        container.addView(valueBox)

        val bottom = ThemeHelper.row(ctx)
        bottom.addView(TextView(ctx).apply {
            text = key.propertyHint
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(ThemeHelper.muted(ctx))
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 6)
            }
        })
        bottom.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_copy,
                "Copy ${key.label}",
                tint = ThemeHelper.muted(ctx),
                sizeDp = 30
            ) {
                if (rawVal.isNotEmpty()) ThemeHelper.copyToClipboard(ctx, key.label, rawVal)
            }
        )
        bottom.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
        })
        bottom.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_pin,
                if (pinned) "Unpin ${key.label}" else "Pin ${key.label}",
                tint = if (pinned) ThemeHelper.primary(ctx) else ThemeHelper.muted(ctx),
                bgColor = if (pinned) ThemeHelper.primaryContainer(ctx) else ThemeHelper.surfaceHigh(ctx),
                sizeDp = 30
            ) {
                act.mutateActiveProfile { p ->
                    val next = p.pinnedFields.toMutableSet()
                    if (!next.add(key)) next.remove(key)
                    p.copy(pinnedFields = next)
                }
            }
        )
        bottom.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 6), 1)
        })
        bottom.addView(
            ThemeHelper.iconButton(
                ctx,
                R.drawable.ic_dice,
                "Regenerate ${key.label}",
                tint = ThemeHelper.secondary(ctx),
                sizeDp = 30
            ) {
                val fresh = Randomizer.randomizeField(key, device, country)
                act.mutateActiveProfile { p ->
                    p.copy(values = p.values + (key to fresh))
                }
            }
        )
        container.addView(bottom)

        return container
    }

    // One-Handed Modal Bottom Sheet Field Editor
    private fun showEditFieldSheet(
        act: MainActivity,
        profile: SpoofProfile,
        device: DeviceProfile,
        country: CountryProfile,
        key: FieldKey
    ) {
        val ctx = requireContext()
        val current = profile.valueOf(key)

        if (key == FieldKey.ESIM_ENABLED) {
            val options = arrayOf("true (eSIM supported)", "false (physical SIM only)")
            val checked = if (current.equals("true", ignoreCase = true)) 0 else 1
            MaterialAlertDialogBuilder(ctx)
                .setTitle(key.label)
                .setSingleChoiceItems(options, checked) { dialog, which ->
                    val newVal = if (which == 0) "true" else "false"
                    act.mutateActiveProfile { p ->
                        p.copy(values = p.values + (key to newVal))
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }

        val dialog = BottomSheetDialog(ctx)
        val root = ThemeHelper.column(ctx, 18).apply {
            setBackgroundColor(ThemeHelper.surface(ctx))
        }
        val titleRow = ThemeHelper.row(ctx).apply {
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 4))
        }
        titleRow.addView(TextView(ctx).apply {
            text = "Edit ${key.label}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        titleRow.addView(
            ThemeHelper.iconButton(ctx, R.drawable.ic_copy, "Copy value", sizeDp = 34) {
                if (current.isNotEmpty()) ThemeHelper.copyToClipboard(ctx, key.label, current)
            }
        )
        root.addView(titleRow)

        root.addView(TextView(ctx).apply {
            text = key.propertyHint
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ThemeHelper.muted(ctx))
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 10))
        })

        val input = EditText(ctx).apply {
            setText(current)
            setSelection(text.length)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.2f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setHintTextColor(ThemeHelper.muted(ctx))
            hint = "Enter value"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = ThemeHelper.roundedBg(
                ThemeHelper.surfaceHigh(ctx),
                ThemeHelper.dp(ctx, 14).toFloat(),
                ThemeHelper.outline(ctx),
                ThemeHelper.dp(ctx, 1)
            )
            val p = ThemeHelper.dp(ctx, 12)
            setPadding(p, p, p, p)
        }
        val statusText = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, ThemeHelper.dp(ctx, 6), 0, ThemeHelper.dp(ctx, 12))
        }
        fun refreshValidation(value: String) {
            val badge = validationBadge(key, value.trim())
            if (badge == null) {
                statusText.visibility = View.GONE
            } else {
                statusText.visibility = View.VISIBLE
                val (fg, _) = ThemeHelper.statusColors(ctx, badge.second, ThemeHelper.isLight(act.draftConfig))
                statusText.setTextColor(fg)
                statusText.text = when (badge.second) {
                    StatusTone.OK -> "✓ Valid format (${badge.first})"
                    else -> "⚠ ${validationHint(key)}"
                }
            }
        }
        refreshValidation(current)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                refreshValidation(s?.toString().orEmpty())
            }
        })
        root.addView(input)
        root.addView(statusText)

        val btnRow = ThemeHelper.row(ctx).apply {
            setPadding(0, ThemeHelper.dp(ctx, 4), 0, 0)
        }
        btnRow.addView(
            ThemeHelper.outlinedButton(ctx, "Reset", R.drawable.ic_dice) {
                val fresh = Randomizer.randomizeField(key, device, country)
                input.setText(fresh)
                input.setSelection(fresh.length)
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ThemeHelper.dp(ctx, 8)
            }
        )
        btnRow.addView(
            ThemeHelper.primaryButton(ctx, "Apply", R.drawable.ic_check) {
                val value = input.text.toString().trim()
                act.mutateActiveProfile { p ->
                    p.copy(values = p.values + (key to value))
                }
                dialog.dismiss()
            }.apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.show()
    }

    // Identity History Bottom Sheet (Last 5 Snapshots)
    private fun showHistorySheet(act: MainActivity, light: Boolean) {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx)
        val root = ThemeHelper.column(ctx, 16).apply {
            setBackgroundColor(ThemeHelper.surface(ctx))
        }
        val history = ConfigStore.loadHistory(ctx)
        val head = ThemeHelper.row(ctx).apply {
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 10))
        }
        head.addView(TextView(ctx).apply {
            text = "Identity History (Last 5)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (history.isNotEmpty()) {
            head.addView(
                ThemeHelper.outlinedButton(ctx, "Clear") {
                    ConfigStore.clearHistory(ctx)
                    dialog.dismiss()
                }.apply { minHeight = ThemeHelper.dp(ctx, 32) }
            )
        }
        root.addView(head)

        if (history.isEmpty()) {
            root.addView(TextView(ctx).apply {
                text = "No snapshots saved yet. Snapshots are recorded automatically before every Randomize, Template, or Save."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(ThemeHelper.muted(ctx))
                setPadding(0, ThemeHelper.dp(ctx, 10), 0, ThemeHelper.dp(ctx, 20))
            })
        } else {
            val fmt = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US)
            history.forEach { snap ->
                val dev = DeviceProfiles.byId(snap.profile.deviceId)
                val itemCard = ThemeHelper.card(ctx, elevated = true, cornerDp = 14)
                ThemeHelper.attachSpringPress(itemCard)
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
                    text = "${dev.label} • ${snap.profile.countryIso}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(ThemeHelper.onSurface(ctx))
                    setTypeface(typeface, Typeface.BOLD)
                })
                col.addView(TextView(ctx).apply {
                    text = "${snap.label} • ${fmt.format(Date(snap.timestamp))}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                    setTextColor(ThemeHelper.muted(ctx))
                })
                row.addView(col)
                row.addView(ThemeHelper.pill(ctx, "RESTORE", StatusTone.OK, light))
                itemCard.addView(row)
                itemCard.setOnClickListener {
                    ThemeHelper.haptic(it)
                    act.restoreProfileSnapshot(snap.profile)
                    dialog.dismiss()
                }
                root.addView(itemCard, ThemeHelper.cardParams(ctx, 8))
            }
        }
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showDevicePicker(act: MainActivity, profile: SpoofProfile, light: Boolean) {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx)
        var selectedBrand = "All"
        var query = ""

        val root = ThemeHelper.column(ctx, 16).apply {
            setBackgroundColor(ThemeHelper.surface(ctx))
        }
        val titleRow = ThemeHelper.row(ctx).apply {
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 10))
        }
        titleRow.addView(TextView(ctx).apply {
            text = "Select Device Preset"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        titleRow.addView(ThemeHelper.pill(ctx, "${DeviceProfiles.all.size} DEVICES", StatusTone.OK, light))
        root.addView(titleRow)

        val searchBox = buildSearchInput(ctx, "Search POCO, Pixel, Galaxy, model, or SoC")
        root.addView(searchBox, ThemeHelper.cardParams(ctx, 10))

        val brandScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeHelper.dp(ctx, 10) }
        }
        val brandChips = ChipGroup(ctx).apply {
            isSingleLine = true
            chipSpacingHorizontal = ThemeHelper.dp(ctx, 8)
        }
        brandScroll.addView(brandChips)
        root.addView(brandScroll)

        val listScroll = NestedScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ThemeHelper.dp(ctx, 420)
            )
        }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        fun renderList() {
            val favSet = act.draftConfig.favoriteDeviceIds
            val recents = act.draftConfig.recentDeviceIds
            val chipTabs = listOf("All", "★ Favorites", "Recent") + DeviceProfiles.brands().drop(1)

            brandChips.removeAllViews()
            chipTabs.forEach { b ->
                val active = b.equals(selectedBrand, ignoreCase = true)
                val count = when (b) {
                    "All" -> DeviceProfiles.all.size
                    "★ Favorites" -> favSet.size
                    "Recent" -> recents.size
                    else -> DeviceProfiles.all.count { it.brand.equals(b, ignoreCase = true) }
                }
                brandChips.addView(styleChip(ctx, "$b ($count)", active) {
                    selectedBrand = b
                    renderList()
                })
            }

            listCol.removeAllViews()
            val q = query.trim().lowercase()
            val baseList = when (selectedBrand) {
                "★ Favorites" -> DeviceProfiles.all.filter { favSet.contains(it.id) }
                "Recent" -> recents.mapNotNull { id -> DeviceProfiles.all.firstOrNull { it.id == id } }
                "All" -> DeviceProfiles.all.sortedByDescending { favSet.contains(it.id) }
                else -> DeviceProfiles.all.filter { it.brand.equals(selectedBrand, ignoreCase = true) }
            }
            val filtered = baseList.filter { d ->
                q.isEmpty() ||
                    d.label.lowercase().contains(q) ||
                    d.model.lowercase().contains(q) ||
                    d.brand.lowercase().contains(q) ||
                    d.socModel.lowercase().contains(q) ||
                    d.chipsetFamily.lowercase().contains(q) ||
                    d.device.lowercase().contains(q)
            }
            if (filtered.isEmpty()) {
                listCol.addView(TextView(ctx).apply {
                    text = "No matching devices."
                    setTextColor(ThemeHelper.muted(ctx))
                    setPadding(0, ThemeHelper.dp(ctx, 16), 0, ThemeHelper.dp(ctx, 16))
                    gravity = Gravity.CENTER
                })
                return
            }
            filtered.forEach { d ->
                val isCurrent = d.id == profile.deviceId
                val isFav = favSet.contains(d.id)
                val itemCard = ThemeHelper.card(
                    ctx,
                    elevated = true,
                    cornerDp = 14,
                    strokeOverride = if (isCurrent) ThemeHelper.primary(ctx) else null
                )
                val itemRow = ThemeHelper.row(ctx).apply {
                    val p = ThemeHelper.dp(ctx, 12)
                    setPadding(p, p, p, p)
                }
                val itemCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = ThemeHelper.dp(ctx, 8)
                    }
                }
                itemCol.addView(TextView(ctx).apply {
                    text = d.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(ThemeHelper.onSurface(ctx))
                    setTypeface(typeface, Typeface.BOLD)
                })
                itemCol.addView(TextView(ctx).apply {
                    text = "${d.model} • ${d.socModel}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                    setTextColor(ThemeHelper.muted(ctx))
                    setPadding(0, ThemeHelper.dp(ctx, 2), 0, ThemeHelper.dp(ctx, 4))
                })
                val badgeRow = ThemeHelper.row(ctx)
                badgeRow.addView(ThemeHelper.pill(ctx, "A${d.release}", StatusTone.OK, light))
                badgeRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 5), 1) })
                badgeRow.addView(ThemeHelper.pill(ctx, d.chipsetFamily, StatusTone.IDLE, light))
                badgeRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(ThemeHelper.dp(ctx, 5), 1) })
                badgeRow.addView(
                    ThemeHelper.pill(
                        ctx,
                        if (d.supportsEsim) "eSIM" else "pSIM",
                        if (d.supportsEsim) StatusTone.OK else StatusTone.IDLE,
                        light
                    )
                )
                itemCol.addView(badgeRow)
                itemRow.addView(itemCol)

                // Star Favorite toggle
                itemRow.addView(TextView(ctx).apply {
                    text = if (isFav) "★" else "☆"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    setTextColor(if (isFav) ThemeHelper.primary(ctx) else ThemeHelper.muted(ctx))
                    setPadding(ThemeHelper.dp(ctx, 8), ThemeHelper.dp(ctx, 4), ThemeHelper.dp(ctx, 4), ThemeHelper.dp(ctx, 4))
                    setOnClickListener {
                        ThemeHelper.haptic(it)
                        act.toggleFavoriteDevice(d.id)
                        renderList()
                    }
                })

                itemCard.addView(itemRow)
                itemCard.setOnClickListener {
                    ThemeHelper.haptic(it)
                    act.recordRecentDevice(d.id)
                    act.mutateActiveProfile { p -> Randomizer.applyDevicePreset(p, d) }
                    dialog.dismiss()
                }
                listCol.addView(itemCard, ThemeHelper.cardParams(ctx, 8))
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                renderList()
            }
        })

        renderList()
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showCountryPicker(act: MainActivity, profile: SpoofProfile, light: Boolean) {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx)
        var query = ""

        val root = ThemeHelper.column(ctx, 16).apply {
            setBackgroundColor(ThemeHelper.surface(ctx))
        }
        val titleRow = ThemeHelper.row(ctx).apply {
            setPadding(0, 0, 0, ThemeHelper.dp(ctx, 10))
        }
        titleRow.addView(TextView(ctx).apply {
            text = "Select Country & Carrier"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(ThemeHelper.onSurface(ctx))
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        titleRow.addView(ThemeHelper.pill(ctx, "${CountryProfiles.all.size} PRESETS", StatusTone.IDLE, light))
        root.addView(titleRow)

        val searchBox = buildSearchInput(ctx, "Search country, ISO, carrier, or CSC")
        root.addView(searchBox, ThemeHelper.cardParams(ctx, 10))

        val listScroll = NestedScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ThemeHelper.dp(ctx, 410)
            )
        }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        val currentOp = profile.valueOf(FieldKey.OPERATOR_NAME)

        fun renderList() {
            listCol.removeAllViews()
            val q = query.trim().lowercase()
            val filtered = CountryProfiles.all.filter { c ->
                q.isEmpty() ||
                    c.name.lowercase().contains(q) ||
                    c.iso.lowercase().contains(q) ||
                    c.operatorName.lowercase().contains(q) ||
                    c.salesCode.lowercase().contains(q) ||
                    c.mccMnc.contains(q)
            }
            if (filtered.isEmpty()) {
                listCol.addView(TextView(ctx).apply {
                    text = "No matching countries."
                    setTextColor(ThemeHelper.muted(ctx))
                    setPadding(0, ThemeHelper.dp(ctx, 16), 0, ThemeHelper.dp(ctx, 16))
                    gravity = Gravity.CENTER
                })
                return
            }
            filtered.forEach { c ->
                val isCurrent = c.iso.equals(profile.countryIso, ignoreCase = true) &&
                    c.operatorName.equals(currentOp, ignoreCase = true)
                val itemCard = ThemeHelper.card(
                    ctx,
                    elevated = true,
                    cornerDp = 14,
                    strokeOverride = if (isCurrent) ThemeHelper.primary(ctx) else null
                )
                val itemRow = ThemeHelper.row(ctx).apply {
                    val p = ThemeHelper.dp(ctx, 12)
                    setPadding(p, p, p, p)
                }
                val itemCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = ThemeHelper.dp(ctx, 8)
                    }
                }
                itemCol.addView(TextView(ctx).apply {
                    text = "${c.flag} ${c.name}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(ThemeHelper.onSurface(ctx))
                    setTypeface(typeface, Typeface.BOLD)
                })
                itemCol.addView(TextView(ctx).apply {
                    text = "${c.operatorName} • MCC/MNC ${c.mcc}/${c.mnc} • ${c.timezone} • ${c.localeTag}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                    setTextColor(ThemeHelper.muted(ctx))
                    setPadding(0, ThemeHelper.dp(ctx, 2), 0, 0)
                })
                itemRow.addView(itemCol)
                itemRow.addView(ThemeHelper.pill(ctx, c.salesCode, StatusTone.IDLE, light))
                itemCard.addView(itemRow)
                itemCard.setOnClickListener {
                    ThemeHelper.haptic(it)
                    act.mutateActiveProfile { p -> Randomizer.applyCountryPreset(p, c) }
                    dialog.dismiss()
                }
                listCol.addView(itemCard, ThemeHelper.cardParams(ctx, 8))
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                renderList()
            }
        })

        renderList()
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showNewProfileDialog(act: MainActivity, baseProfile: SpoofProfile, cloneValues: Boolean) {
        val ctx = requireContext()
        val wrapper = ThemeHelper.column(ctx, 18)
        val input = buildSearchInput(ctx, if (cloneValues) "${baseProfile.name} Copy" else "e.g., POCO India, Pixel US")
        if (cloneValues) {
            input.setText("${baseProfile.name} Copy")
            input.setSelection(input.text.length)
        }
        wrapper.addView(input)

        MaterialAlertDialogBuilder(ctx)
            .setTitle(if (cloneValues) "Clone Profile" else "New Custom Profile")
            .setView(wrapper)
            .setPositiveButton(if (cloneValues) "Clone" else "Create") { _, _ ->
                val rawName = input.text.toString().trim()
                val name = if (rawName.isNotEmpty()) rawName else "Profile ${act.draftConfig.customProfiles.size + 1}"
                val newId = "prof_${UUID.randomUUID().toString().take(8)}"
                val created = if (cloneValues) {
                    baseProfile.copy(id = newId, name = name)
                } else {
                    Randomizer.createProfile(
                        id = newId,
                        name = name,
                        device = DeviceProfiles.byId(baseProfile.deviceId),
                        country = CountryProfiles.byIsoAndOperator(
                            baseProfile.countryIso,
                            baseProfile.valueOf(FieldKey.OPERATOR_NAME)
                        )
                    )
                }
                act.activeProfileId = newId
                act.mutateDraft { cfg -> cfg.copy(customProfiles = cfg.customProfiles + created) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRenameProfileDialog(act: MainActivity, profile: SpoofProfile) {
        val ctx = requireContext()
        val wrapper = ThemeHelper.column(ctx, 18)
        val input = buildSearchInput(ctx, "Profile name").apply {
            setText(profile.name)
            setSelection(text.length)
        }
        wrapper.addView(input)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Rename Profile")
            .setView(wrapper)
            .setPositiveButton("Rename") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    act.mutateActiveProfile { p -> p.copy(name = newName) }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteProfile(act: MainActivity, profile: SpoofProfile) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete ${profile.name}?")
            .setMessage("Any apps assigned to this profile will revert to Global Default.")
            .setPositiveButton("Delete") { _, _ ->
                act.activeProfileId = SpoofProfile.GLOBAL_ID
                act.mutateDraft { cfg ->
                    cfg.copy(
                        customProfiles = cfg.customProfiles.filterNot { it.id == profile.id },
                        appProfileMap = cfg.appProfileMap.filterValues { it != profile.id }
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun buildSearchInput(ctx: Context, hintText: String): EditText = EditText(ctx).apply {
        hint = hintText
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
    }

    private fun styleChip(ctx: Context, label: String, selected: Boolean, onClick: () -> Unit): Chip =
        Chip(ctx).apply {
            text = label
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
                onClick()
            }
        }

    private fun validationBadge(key: FieldKey, value: String): Pair<String, StatusTone>? = when (key) {
        FieldKey.IMEI -> if (Randomizer.isValidImei(value)) "LUHN OK" to StatusTone.OK else "INVALID" to StatusTone.ERR
        FieldKey.EID -> if (Randomizer.isValidEid(value)) "LUHN OK" to StatusTone.OK else "INVALID" to StatusTone.ERR
        FieldKey.WIFI_MAC -> if (Randomizer.isValidMac(value)) "VALID" to StatusTone.OK else "FORMAT" to StatusTone.ERR
        FieldKey.ANDROID_ID -> if (Randomizer.isValidAndroidId(value)) "HEX OK" to StatusTone.OK else "FORMAT" to StatusTone.ERR
        FieldKey.DRM_ID -> if (Randomizer.isValidDrmId(value)) "HEX OK" to StatusTone.OK else "FORMAT" to StatusTone.ERR
        FieldKey.SECURITY_PATCH -> if (Randomizer.isValidSecurityPatch(value)) "DATE OK" to StatusTone.OK else "FORMAT" to StatusTone.ERR
        else -> null
    }

    private fun validationHint(key: FieldKey): String = when (key) {
        FieldKey.IMEI -> "Expects 15 digits passing Luhn check"
        FieldKey.EID -> "Expects 32 digits passing Luhn check"
        FieldKey.WIFI_MAC -> "Expects XX:XX:XX:XX:XX:XX hex format"
        FieldKey.ANDROID_ID -> "Expects 16 hexadecimal characters"
        FieldKey.DRM_ID -> "Expects 64 hexadecimal characters (32 bytes)"
        FieldKey.SECURITY_PATCH -> "Expects YYYY-MM-DD (e.g., 2026-10-05)"
        else -> ""
    }
}
