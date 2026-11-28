package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.BuildConfig
import com.patronhubdevs.modernclock.core.about.AboutConfig
import com.patronhubdevs.modernclock.core.about.AboutInfoFactory
import com.patronhubdevs.modernclock.core.about.AboutInputs
import com.patronhubdevs.modernclock.core.about.Changelog
import com.patronhubdevs.modernclock.core.about.ReleaseNotes
import com.patronhubdevs.modernclock.core.about.SafeLinks
import com.patronhubdevs.modernclock.core.about.TechEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutInfoTest {
    private fun inputs(
        versionName: String = "1.0.0", versionCode: Long = 1, buildType: String = "debug",
        tech: List<TechEntry> = emptyList(), product: String? = null, year: Int = 2026,
        changelog: List<ReleaseNotes> = Changelog.releases,
    ) = AboutInputs("Modern Clock", versionName, versionCode, "com.patronhubdevs.modernclock", buildType, "15", 35, tech, product, year, changelog)

    // ---- identity ----
    @Test fun publisherIdentityIsMandatoryAndHttps() {
        assertEquals("PatronHubDevs IT Services", AboutConfig.PUBLISHER_NAME)
        assertEquals("https://patronhubdevs.com", AboutConfig.PUBLISHER_WEBSITE)
        assertEquals("Official Website", AboutConfig.PUBLISHER_WEBSITE_LABEL)
        assertEquals("Official Product Website", AboutConfig.PRODUCT_WEBSITE_LABEL)
        assertTrue(SafeLinks.isSafeHttps(AboutConfig.PUBLISHER_WEBSITE))
    }

    @Test fun infoCarriesRuntimeValuesAndPublisher() {
        val i = AboutInfoFactory.create(inputs())
        assertEquals("Modern Clock", i.appName)
        assertEquals("1.0.0", i.versionName)
        assertEquals(1L, i.buildNumber)
        assertEquals("PatronHubDevs IT Services", i.publisher)
        assertEquals("com.patronhubdevs.modernclock", i.packageName)
        assertEquals("Android 15 (API 35)", i.androidVersion)
        assertEquals("https://patronhubdevs.com", i.publisherWebsite)
    }

    @Test fun buildTypeIsLabelled() {
        assertEquals("Debug", AboutInfoFactory.buildTypeLabel("debug"))
        assertEquals("Release", AboutInfoFactory.buildTypeLabel("release"))
        assertEquals("Unknown", AboutInfoFactory.buildTypeLabel(" "))
    }

    // ---- copyright ----
    @Test fun copyrightUsesGivenYearAndPublisherOnly() {
        assertEquals("© 2026 PatronHubDevs IT Services. All rights reserved.", AboutInfoFactory.copyright(2026))
        assertEquals("© 2031 PatronHubDevs IT Services. All rights reserved.", AboutInfoFactory.create(inputs(year = 2031)).copyright)
    }

    // ---- conditional sections ----
    @Test fun technologyOmittedWhenNothingRealToShow() {
        assertTrue(AboutInfoFactory.create(inputs()).technology.isEmpty())
        val blanks = listOf(TechEntry("ZXing", ""), TechEntry(" ", "1.0"))
        assertTrue(AboutInfoFactory.create(inputs(tech = blanks)).technology.isEmpty())
        val real = listOf(TechEntry("ZXing", "3.5.3"))
        assertEquals(real, AboutInfoFactory.create(inputs(tech = real)).technology)
    }

    @Test fun bundledLibraryVersionsArePresent() {
        assertFalse(BuildConfig.ZXING_VERSION.isBlank())
        assertFalse(BuildConfig.CAMERAX_VERSION.isBlank())
    }

    @Test fun productWebsiteOmittedUntilAssigned() {
        assertNull("Modern Clock has no assigned product website; it must not be invented", AboutConfig.PRODUCT_WEBSITE)
        assertNull(AboutInfoFactory.create(inputs(product = AboutConfig.PRODUCT_WEBSITE)).productWebsite)
    }

    @Test fun productWebsiteShownOnlyWhenAssignedAndSafe() {
        assertEquals("https://videosphere.patronhubdevs.com", AboutInfoFactory.create(inputs(product = "https://videosphere.patronhubdevs.com")).productWebsite)
        assertNull(SafeLinks.validProductWebsite(null))
        assertNull(SafeLinks.validProductWebsite("http://my-weather.patronhubdevs.com"))     // not https
        assertNull(SafeLinks.validProductWebsite("https://patronhubdevs.com"))                // publisher root is not a product site
        assertNull(SafeLinks.validProductWebsite("https://www.patronhubdevs.com"))
        assertNull(SafeLinks.validProductWebsite("https://patronhubdevs.com.evil.example"))   // look-alike host
        assertNull(SafeLinks.validProductWebsite("https://example.com"))
    }

    // ---- link safety ----
    @Test fun onlyPlainHttpsLinksAreSafe() {
        assertTrue(SafeLinks.isSafeHttps("https://patronhubdevs.com"))
        assertFalse(SafeLinks.isSafeHttps("http://patronhubdevs.com"))
        assertFalse(SafeLinks.isSafeHttps("javascript:alert(1)"))
        assertFalse(SafeLinks.isSafeHttps("intent://x#Intent;end"))
        assertFalse(SafeLinks.isSafeHttps("https://user:pw@patronhubdevs.com"))
        assertFalse(SafeLinks.isSafeHttps("https:///no-host"))
        assertFalse(SafeLinks.isSafeHttps("not a url"))
        assertFalse(SafeLinks.isSafeHttps(""))
        assertFalse(SafeLinks.isSafeHttps(null))
    }

    // ---- changelog / version mapping ----
    @Test fun changelogHasAnEntryForTheInstalledVersion() {
        val n = Changelog.forVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
        assertNotNull("Add a Changelog entry for ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", n)
        assertTrue(n!!.sections().isNotEmpty())
    }

    @Test fun changelogNeverShowsOtherOrNewerVersions() {
        assertNull(Changelog.forVersion("9.9.9", 99))
        assertNull(Changelog.forVersion("1.0.0", 2))   // right name, wrong build
        assertNull(Changelog.forVersion("1.0.1", 1))   // wrong name, right build
        val older = listOf(ReleaseNotes("1.0.0", 1, newFeatures = listOf("a")), ReleaseNotes("2.0.0", 5, newFeatures = listOf("b")))
        assertEquals("1.0.0", AboutInfoFactory.create(inputs(changelog = older)).releaseNotes?.versionName)
        assertNull(AboutInfoFactory.create(inputs(versionName = "1.5.0", versionCode = 3, changelog = older)).releaseNotes)
    }

    @Test fun noChangelogEntryIsNewerThanThisBuild() {
        assertTrue(Changelog.releases.all { it.versionCode <= BuildConfig.VERSION_CODE })
        assertEquals(Changelog.releases.size, Changelog.releases.map { it.versionCode }.distinct().size)
    }

    @Test fun emptyCategoriesAreNotListed() {
        val n = ReleaseNotes("1.0.1", 2, bugFixes = listOf("Fixed X"), security = listOf("Hardened Y"))
        assertEquals(listOf("Bug fixes", "Security enhancements"), n.sections().map { it.first })
    }
}
