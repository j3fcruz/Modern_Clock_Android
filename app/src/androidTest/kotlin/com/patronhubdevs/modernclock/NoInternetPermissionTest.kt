package com.patronhubdevs.modernclock

import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** Privacy guarantee: the installed app must not request network access. */
@RunWith(AndroidJUnit4::class)
class NoInternetPermissionTest {
    @Test fun manifestDeclaresNoInternet() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toList().orEmpty()
        assertFalse(requested.contains("android.permission.INTERNET"))
    }
}
