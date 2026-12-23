package io.github.likith007.opendevicemask.xposed

import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.model.SpoofProfile

/** Outcome of resolving the spoof profile for one package. */
sealed interface ProfileLookup {
    data class Found(val profile: SpoofProfile) : ProfileLookup

    /** Config was read fine but this package is not a target: nothing to do. */
    data object NotTarget : ProfileLookup

    /** Config missing or unreadable: the caller must NOT mark the package as done. */
    data class Unavailable(val reason: String) : ProfileLookup
}

/** Number of hook groups registered during the current apply attempt and failures. */
data class ApplyResult(val hooked: Int, val failed: Int) {
    // A zero-error attempt is not a successful installation if no hook registered.
    // Keep the package retryable so an unavailable/late-loaded hook is not reported
    // as ready merely because it returned false instead of throwing.
    val isClean: Boolean get() = failed == 0 && hooked > 0
}

fun resolveProfileLookup(raw: String?, pkg: String): ProfileLookup {
    if (raw.isNullOrBlank()) return ProfileLookup.Unavailable("no config published")
    val config = ConfigStore.parseConfig(raw)
        ?: return ProfileLookup.Unavailable("config unreadable")
    val profile = config.resolveProfileForPackage(pkg) ?: return ProfileLookup.NotTarget
    return ProfileLookup.Found(profile)
}
