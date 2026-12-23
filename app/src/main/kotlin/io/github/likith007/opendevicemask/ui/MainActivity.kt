package io.github.likith007.opendevicemask.ui

import android.graphics.Color
import android.os.Bundle
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import io.github.likith007.opendevicemask.App
import io.github.likith007.opendevicemask.R
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.ConsistencyGuard
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.model.AppConfig
import io.github.likith007.opendevicemask.model.SpoofProfile
import io.github.likith007.opendevicemask.ui.apps.AppsFragment
import io.github.likith007.opendevicemask.ui.dashboard.DashboardFragment
import io.github.likith007.opendevicemask.ui.identity.IdentityFragment
import io.github.likith007.opendevicemask.ui.theme.ThemeHelper
import io.github.likith007.opendevicemask.ui.tools.ToolsFragment

interface ConfigAware {
    fun onStateUpdated()
}

class MainActivity : AppCompatActivity() {

    lateinit var savedConfig: AppConfig
        private set

    lateinit var draftConfig: AppConfig
        private set

    var activeProfileId: String = SpoofProfile.GLOBAL_ID
    var lastRandomizeAt: Long = 0L
        private set

    private lateinit var rootContainer: ViewGroup
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var saveDock: MaterialCardView
    private lateinit var saveDockText: TextView
    private lateinit var btnSaveRestartDock: View

    private val serviceListener = App.ServiceListener {
        notifyAllTabs()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        savedConfig = ConfigStore.load(this)
        draftConfig = savedConfig
        ThemeHelper.applyTheme(this, savedConfig)

        super.onCreate(savedInstanceState)
        if (savedConfig.secureScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        bottomNav = findViewById(R.id.bottomNav)
        saveDock = findViewById(R.id.saveDock)
        saveDockText = findViewById(R.id.saveDockText)
        btnSaveRestartDock = findViewById(R.id.btnSaveRestartDock)

        if (!ThemeHelper.isLight(savedConfig) && savedConfig.pureOledBlack) {
            rootContainer.setBackgroundColor(Color.BLACK)
            bottomNav.setBackgroundColor(Color.BLACK)
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, 0)
            bottomNav.setPadding(0, 0, 0, bars.bottom)
            insets
        }

        findViewById<View>(R.id.btnDiscardDock).setOnClickListener { discardDraft() }
        findViewById<View>(R.id.btnSaveDock).setOnClickListener { saveDraft() }
        btnSaveRestartDock.setOnClickListener {
            saveDraft()
            forceStopAllEnabledApps()
        }

        setupFragments(savedInstanceState)
        bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        updateSaveDock(animate = false)
        App.addServiceListener(serviceListener)
    }

    override fun onDestroy() {
        App.removeServiceListener(serviceListener)
        super.onDestroy()
    }

    private fun setupFragments(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) return
        val dash = DashboardFragment()
        val identity = IdentityFragment()
        val apps = AppsFragment()
        val tools = ToolsFragment()
        supportFragmentManager.beginTransaction()
            .add(R.id.fragmentContainer, dash, TAG_DASHBOARD)
            .add(R.id.fragmentContainer, identity, TAG_IDENTITY).hide(identity)
            .add(R.id.fragmentContainer, apps, TAG_APPS).hide(apps)
            .add(R.id.fragmentContainer, tools, TAG_TOOLS).hide(tools)
            .commitNow()
    }

    private fun showTab(menuId: Int) {
        val targetTag = when (menuId) {
            R.id.nav_dashboard -> TAG_DASHBOARD
            R.id.nav_identity -> TAG_IDENTITY
            R.id.nav_apps -> TAG_APPS
            R.id.nav_tools -> TAG_TOOLS
            else -> TAG_DASHBOARD
        }
        val tx = supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
        for (tag in ALL_TAGS) {
            val f = supportFragmentManager.findFragmentByTag(tag) ?: continue
            if (tag == targetTag) {
                tx.show(f)
                (f as? ConfigAware)?.onStateUpdated()
            } else {
                tx.hide(f)
            }
        }
        tx.commitAllowingStateLoss()
    }

    fun openTab(menuId: Int) {
        bottomNav.selectedItemId = menuId
    }

    fun activeProfile(): SpoofProfile = draftConfig.profileById(activeProfileId)

    fun savedActiveProfile(): SpoofProfile = savedConfig.profileById(activeProfileId)

    fun mutateDraft(transform: (AppConfig) -> AppConfig) {
        draftConfig = transform(draftConfig)
        updateSaveDock(animate = true)
        notifyAllTabs()
    }

    fun mutateActiveProfile(transform: (SpoofProfile) -> SpoofProfile) {
        mutateDraft { cfg ->
            if (activeProfileId == SpoofProfile.GLOBAL_ID) {
                cfg.copy(globalProfile = transform(cfg.globalProfile))
            } else {
                val updated = cfg.customProfiles.map { p ->
                    if (p.id == activeProfileId) transform(p) else p
                }
                cfg.copy(customProfiles = updated)
            }
        }
    }

    fun toggleFavoriteDevice(deviceId: String) {
        saveAndApplyImmediate({ cfg ->
            val next = cfg.favoriteDeviceIds.toMutableSet()
            if (!next.add(deviceId)) next.remove(deviceId)
            cfg.copy(favoriteDeviceIds = next)
        })
    }

    fun recordRecentDevice(deviceId: String) {
        val next = listOf(deviceId) + draftConfig.recentDeviceIds.filterNot { it == deviceId }
        draftConfig = draftConfig.copy(recentDeviceIds = next.take(8))
    }

    fun saveAndApplyImmediate(transform: (AppConfig) -> AppConfig, recreateUi: Boolean = false) {
        val updated = transform(draftConfig)
        val result = ConfigStore.save(this, updated)
        if (result.localOk) {
            savedConfig = ConfigStore.load(this)
            draftConfig = savedConfig
        } else {
            draftConfig = updated
        }
        if (savedConfig.secureScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        updateSaveDock(animate = true)
        notifyAllTabs()
        if (recreateUi) {
            recreate()
        } else {
            Snackbar.make(bottomNav, result.message, Snackbar.LENGTH_SHORT)
                .setAnchorView(bottomNav)
                .show()
        }
    }

    fun saveDraft() {
        ConfigStore.pushHistory(this, "Saved • ${savedActiveProfile().name}", savedActiveProfile())
        val result = ConfigStore.save(this, draftConfig)
        if (result.localOk) {
            savedConfig = ConfigStore.load(this)
            draftConfig = savedConfig
        }
        ConfigStore.appendLog(this, if (result.localOk) "OK" else "ERROR", "OpenDeviceMask", "Save", result.message)
        updateSaveDock(animate = true)
        notifyAllTabs()
        val msg = if (result.localOk && draftConfig.targetPackages.isNotEmpty()) {
            "${result.message} • Force-stop target apps"
        } else {
            result.message
        }
        Snackbar.make(bottomNav, msg, Snackbar.LENGTH_LONG)
            .setAnchorView(bottomNav)
            .show()
    }

    fun freshIdentityOneTap() {
        val previous = activeProfile()
        ConfigStore.pushHistory(this, "Before Fresh Identity", previous)
        val fresh = ConsistencyGuard.autoSync(Randomizer.randomizeAllUnpinned(previous))
        lastRandomizeAt = System.currentTimeMillis()
        val nextCfg = if (activeProfileId == SpoofProfile.GLOBAL_ID) {
            draftConfig.copy(globalProfile = fresh)
        } else {
            draftConfig.copy(customProfiles = draftConfig.customProfiles.map {
                if (it.id == activeProfileId) fresh else it
            })
        }
        val res = ConfigStore.save(this, nextCfg)
        if (res.localOk) {
            savedConfig = ConfigStore.load(this)
            draftConfig = savedConfig
        }
        ConfigStore.appendLog(
            this, if (res.localOk) "OK" else "ERROR", "OpenDeviceMask", "FreshIdentity",
            if (res.localOk) "Randomized and saved (${res.message})" else "Not saved: ${res.message}"
        )
        updateSaveDock(animate = true)
        notifyAllTabs()
        if (!res.localOk) {
            Snackbar.make(bottomNav, "Fresh identity NOT saved: ${res.message}", Snackbar.LENGTH_LONG)
                .setAnchorView(bottomNav)
                .show()
            return
        }
        if (savedConfig.rootForceStopEnabled && savedConfig.targetPackages.isNotEmpty()) {
            forceStopAllEnabledApps()
        } else {
            Snackbar.make(bottomNav, "Fresh identity saved (${previous.pinnedFields.size} pinned)", Snackbar.LENGTH_LONG)
                .setAnchorView(bottomNav)
                .setAction("Undo") {
                    restoreProfileSnapshot(previous)
                }
                .show()
        }
    }

    fun restoreProfileSnapshot(snapshot: SpoofProfile) {
        mutateActiveProfile {
            snapshot.copy(id = activeProfileId, name = activeProfile().name)
        }
        Snackbar.make(bottomNav, "Snapshot restored — tap Save to apply", Snackbar.LENGTH_LONG)
            .setAnchorView(bottomNav)
            .show()
    }

    fun forceStopAllEnabledApps() {
        val targets = savedConfig.targetPackages.filter { SAFE_PKG.matches(it) }
        if (targets.isEmpty()) {
            Snackbar.make(bottomNav, "No target apps enabled", Snackbar.LENGTH_SHORT)
                .setAnchorView(bottomNav)
                .show()
            return
        }
        Thread {
            var stopped = 0
            for (pkg in targets) {
                val ok = try {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop $pkg")).waitFor() == 0
                } catch (_: Throwable) {
                    false
                }
                if (ok) stopped++
            }
            ConfigStore.appendLog(
                applicationContext,
                if (stopped > 0) "OK" else "WARN",
                "OpenDeviceMask",
                "RestartAll",
                "Force-stopped $stopped/${targets.size} target app(s)"
            )
            runOnUiThread {
                val msg = if (stopped > 0) {
                    "Force-stopped $stopped/${targets.size} target app(s)"
                } else {
                    "Root force-stop failed — check su permission"
                }
                Snackbar.make(bottomNav, msg, Snackbar.LENGTH_LONG)
                    .setAnchorView(bottomNav)
                    .show()
            }
        }.start()
    }

    fun discardDraft() {
        draftConfig = savedConfig
        if (draftConfig.allProfiles().none { it.id == activeProfileId }) {
            activeProfileId = SpoofProfile.GLOBAL_ID
        }
        updateSaveDock(animate = true)
        notifyAllTabs()
    }

    fun randomizeWithUndo() {
        val previous = activeProfile()
        ConfigStore.pushHistory(this, "Before Random • ${previous.name}", previous)
        val next = Randomizer.randomizeAllUnpinned(previous)
        lastRandomizeAt = System.currentTimeMillis()
        mutateActiveProfile { next }
        Snackbar.make(bottomNav, "Randomized unpinned fields (${previous.pinnedFields.size} pinned)", Snackbar.LENGTH_LONG)
            .setAnchorView(bottomNav)
            .setAction("Undo") {
                mutateActiveProfile { previous }
            }
            .show()
    }

    fun replaceConfigFromImport(imported: AppConfig) {
        ConfigStore.pushHistory(this, "Before import", savedConfig.globalProfile)
        val res = ConfigStore.save(this, imported)
        if (res.localOk) {
            savedConfig = ConfigStore.load(this)
            draftConfig = savedConfig
            activeProfileId = SpoofProfile.GLOBAL_ID
        }
        ConfigStore.appendLog(
            this, if (res.localOk) "OK" else "ERROR", "OpenDeviceMask", "Import",
            if (res.localOk) "Imported backup (${res.message})" else "Import not saved: ${res.message}"
        )
        updateSaveDock(animate = true)
        notifyAllTabs()
        val msg = if (res.localOk) "Imported \u2022 ${res.message}" else "Import NOT saved: ${res.message}"
        Snackbar.make(bottomNav, msg, Snackbar.LENGTH_LONG)
            .setAnchorView(bottomNav)
            .show()
    }

    fun isDirty(): Boolean {
        return savedConfig.copy(updatedAt = 0L).toJson().toString() !=
            draftConfig.copy(updatedAt = 0L).toJson().toString()
    }

    private fun updateSaveDock(animate: Boolean) {
        val dirty = isDirty()
        if (animate && ::rootContainer.isInitialized) {
            TransitionManager.beginDelayedTransition(rootContainer)
        }
        saveDock.visibility = if (dirty) View.VISIBLE else View.GONE
        if (dirty) {
            val diffs = countProfileChanges()
            saveDockText.text = if (diffs > 0) "$diffs unsaved change(s)" else "Unsaved changes"
            btnSaveRestartDock.visibility =
                if (draftConfig.rootForceStopEnabled && draftConfig.targetPackages.isNotEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun countProfileChanges(): Int {
        var count = 0
        if (savedConfig.targetPackages != draftConfig.targetPackages) count++
        if (savedConfig.appProfileMap != draftConfig.appProfileMap) count++
        if (savedConfig.customProfiles.size != draftConfig.customProfiles.size) count++
        val sp = savedConfig.globalProfile
        val dp = draftConfig.globalProfile
        if (sp.deviceId != dp.deviceId || sp.countryIso != dp.countryIso) count++
        val keys = (sp.values.keys + dp.values.keys).distinct()
        keys.forEach { k ->
            if (sp.values[k] != dp.values[k] || sp.isEnabled(k) != dp.isEnabled(k)) count++
        }
        return count
    }

    fun notifyAllTabs() {
        for (tag in ALL_TAGS) {
            val f: Fragment? = supportFragmentManager.findFragmentByTag(tag)
            if (f != null && f.isAdded && !f.isHidden) {
                (f as? ConfigAware)?.onStateUpdated()
            }
        }
    }

    companion object {
        private const val TAG_DASHBOARD = "tab_dashboard"
        private const val TAG_IDENTITY = "tab_identity"
        private const val TAG_APPS = "tab_apps"
        private const val TAG_TOOLS = "tab_tools"
        private val ALL_TAGS = listOf(TAG_DASHBOARD, TAG_IDENTITY, TAG_APPS, TAG_TOOLS)
        private val SAFE_PKG = Regex("^[a-zA-Z0-9._]+$")
    }
}
