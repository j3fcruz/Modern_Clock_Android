package com.patronhubdevs.modernclock

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.patronhubdevs.modernclock.ui.settings.AboutInfoProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** About values must come from the real device/app, not from constants. */
@RunWith(AndroidJUnit4::class)
class AboutInfoInstrumentedTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun valuesComeFromTheRunningApp() {
        val i = AboutInfoProvider.load(ctx)
        assertEquals(ctx.packageName, i.packageName)
        assertEquals(BuildConfig.VERSION_NAME, i.versionName)
        assertEquals(BuildConfig.VERSION_CODE.toLong(), i.buildNumber)
        assertTrue(i.androidVersion.contains(Build.VERSION.RELEASE))
        assertTrue(i.androidVersion.contains(Build.VERSION.SDK_INT.toString()))
        assertEquals(BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercase() }, i.buildType)
        assertTrue(i.copyright.startsWith("© ${LocalDate.now().year} PatronHubDevs IT Services"))
    }
}
