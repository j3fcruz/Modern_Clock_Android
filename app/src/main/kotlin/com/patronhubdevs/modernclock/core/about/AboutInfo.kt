package com.patronhubdevs.modernclock.core.about

/** One embedded engine/library with the version that is actually bundled in this build. */
data class TechEntry(val name: String, val version: String)

/** Raw values gathered from the Android runtime / build configuration. */
data class AboutInputs(
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
    val buildType: String,
    val androidRelease: String,
    val apiLevel: Int,
    val technology: List<TechEntry>,
    val productWebsite: String?,
    val year: Int,
    val changelog: List<ReleaseNotes> = Changelog.releases,
)

/** Everything the About screen shows. Optional sections are null/empty when they must be omitted. */
data class AboutInfo(
    val appName: String,
    val versionName: String,
    val buildNumber: Long,
    val publisher: String,
    val packageName: String,
    val buildType: String,
    val androidVersion: String,
    val technology: List<TechEntry>,
    val releaseNotes: ReleaseNotes?,
    val productWebsite: String?,
    val publisherWebsite: String,
    val copyright: String,
)

object AboutInfoFactory {
    fun copyright(year: Int) = "© $year ${AboutConfig.PUBLISHER_NAME}. All rights reserved."

    fun buildTypeLabel(raw: String): String = raw.trim().ifEmpty { "unknown" }.replaceFirstChar { it.uppercase() }

    fun create(i: AboutInputs): AboutInfo = AboutInfo(
        appName = i.appName,
        versionName = i.versionName,
        buildNumber = i.versionCode,
        publisher = AboutConfig.PUBLISHER_NAME,
        packageName = i.packageName,
        buildType = buildTypeLabel(i.buildType),
        androidVersion = "Android ${i.androidRelease} (API ${i.apiLevel})",
        // Only real, non-blank runtime/bundle versions; nothing is added to fill space.
        technology = i.technology.filter { it.name.isNotBlank() && it.version.isNotBlank() },
        releaseNotes = Changelog.forVersion(i.versionName, i.versionCode, i.changelog),
        productWebsite = SafeLinks.validProductWebsite(i.productWebsite),
        publisherWebsite = AboutConfig.PUBLISHER_WEBSITE,
        copyright = copyright(i.year),
    )
}
