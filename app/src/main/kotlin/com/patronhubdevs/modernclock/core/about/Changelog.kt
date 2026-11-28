package com.patronhubdevs.modernclock.core.about

/** Release notes for exactly one installed version. Empty categories are not shown. */
data class ReleaseNotes(
    val versionName: String,
    val versionCode: Long,
    val newFeatures: List<String> = emptyList(),
    val improvements: List<String> = emptyList(),
    val bugFixes: List<String> = emptyList(),
    val performance: List<String> = emptyList(),
    val security: List<String> = emptyList(),
) {
    /** (category title, items) for the non-empty categories, in display order. */
    fun sections(): List<Pair<String, List<String>>> = listOf(
        "New features" to newFeatures,
        "Improvements" to improvements,
        "Bug fixes" to bugFixes,
        "Performance enhancements" to performance,
        "Security enhancements" to security,
    ).filter { it.second.isNotEmpty() }
}

/**
 * Version-specific changelog, newest first. Add an entry here for EVERY release (a unit test fails if the
 * current versionName/versionCode has no entry, or if an entry is newer than the build).
 */
object Changelog {
    val releases: List<ReleaseNotes> = listOf(
        ReleaseNotes(
            versionName = "1.1.0",
            versionCode = 2,
            newFeatures = listOf(
                "New app icon",
                "Animated startup screen with sweeping clock hands (Android 12 and newer)",
                "Official PatronHubDevs About screen under Settings → About, with version, build, device and release notes",
            ),
            improvements = listOf(
                "The alarm editor now shows AM / PM in both 12-hour and 24-hour mode, and the summary line includes it",
            ),
        ),
        ReleaseNotes(
            versionName = "1.0.0",
            versionCode = 1,
            newFeatures = listOf(
                "Digital and analog clocks, bedside mode and a Customization Studio",
                "Advanced alarms with built-in and imported sounds, snooze, and smart dismiss challenges including QR",
                "Stopwatch, timers and a world clock",
                "Nine home-screen widgets",
                "Light, dark and AMOLED themes with optional dynamic color",
            ),
            performance = listOf(
                "Clock, stopwatch and timer widgets use the system's own self-updating views instead of polling",
            ),
            security = listOf(
                "No network (INTERNET) permission: the app works fully offline and all data stays on your device",
                "Camera access is requested only when you use the QR dismiss challenge",
            ),
        ),
    )

    /** Notes for exactly this installed version, or null. Never falls back to a newer or different release. */
    fun forVersion(versionName: String, versionCode: Long, releases: List<ReleaseNotes> = Changelog.releases): ReleaseNotes? =
        releases.firstOrNull { it.versionName == versionName && it.versionCode == versionCode }
}
