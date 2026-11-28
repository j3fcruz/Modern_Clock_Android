package com.patronhubdevs.modernclock.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.patronhubdevs.modernclock.BuildConfig
import com.patronhubdevs.modernclock.core.about.AboutConfig
import com.patronhubdevs.modernclock.core.about.AboutInfo
import com.patronhubdevs.modernclock.core.about.AboutInfoFactory
import com.patronhubdevs.modernclock.core.about.AboutInputs
import com.patronhubdevs.modernclock.core.about.SafeLinks
import com.patronhubdevs.modernclock.core.about.TechEntry
import com.patronhubdevs.modernclock.ui.components.SectionCard
import com.patronhubdevs.modernclock.ui.theme.Dimens
import java.time.LocalDate

/** Reads every About value from the running app / build configuration. Nothing here is typed in by hand. */
object AboutInfoProvider {
    fun load(ctx: Context): AboutInfo = AboutInfoFactory.create(
        AboutInputs(
            appName = ctx.applicationInfo.loadLabel(ctx.packageManager).toString(),
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            packageName = ctx.packageName, // actual runtime application ID (includes the .debug suffix on debug builds)
            buildType = BuildConfig.BUILD_TYPE,
            androidRelease = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            technology = listOf(
                TechEntry("QR scanning (ZXing)", BuildConfig.ZXING_VERSION),
                TechEntry("Camera (CameraX)", BuildConfig.CAMERAX_VERSION),
            ),
            productWebsite = AboutConfig.PRODUCT_WEBSITE,
            year = LocalDate.now().year,
        ),
    )
}

/** Opens [url] in the device's default browser. Returns false if the URL is unsafe or no browser exists. */
private fun openInBrowser(ctx: Context, url: String): Boolean {
    if (!SafeLinks.isSafeHttps(url)) return false
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    if (ctx !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try { ctx.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    // Re-read on configuration/locale changes only; all values are local, so this works offline.
    val info = remember { AboutInfoProvider.load(ctx) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("About") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            SectionCard(title = "Application Information") {
                InfoRow("Application name", info.appName)
                InfoRow("Version name", info.versionName)
                InfoRow("Build number", info.buildNumber.toString())
                InfoRow("Publisher", info.publisher)
                InfoRow("Package name", info.packageName)
                InfoRow("Build type", info.buildType)
            }
            SectionCard(title = "Device Information") {
                InfoRow("Android version", info.androidVersion)
            }
            if (info.technology.isNotEmpty()) {
                SectionCard(title = "Technology Information") {
                    info.technology.forEach { InfoRow(it.name, it.version) }
                }
            }
            SectionCard(title = "What's New") {
                val notes = info.releaseNotes
                if (notes == null) {
                    Text("Release notes for this version are not available.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Version ${notes.versionName} (build ${notes.versionCode})", style = MaterialTheme.typography.titleSmall)
                    notes.sections().forEach { (title, items) ->
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Dimens.xs))
                        items.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            info.productWebsite?.let { url ->
                SectionCard(title = "Official Product Website") {
                    LinkRow(Icons.Default.Language, AboutConfig.PRODUCT_WEBSITE_LABEL, url) { if (!openInBrowser(ctx, url)) noBrowser(ctx) }
                }
            }
            SectionCard(title = "Official Publisher Website") {
                Text(info.publisher, style = MaterialTheme.typography.bodyLarge)
                LinkRow(Icons.Default.Business, AboutConfig.PUBLISHER_WEBSITE_LABEL, info.publisherWebsite) {
                    if (!openInBrowser(ctx, info.publisherWebsite)) noBrowser(ctx)
                }
            }
            Text(
                info.copyright,
                Modifier.fillMaxWidth().padding(vertical = Dimens.sm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun noBrowser(ctx: Context) = Toast.makeText(ctx, "No web browser available", Toast.LENGTH_SHORT).show()

@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, url: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.bigTouch)
            .clickable(role = Role.Button, onClickLabel = "Open $label in browser", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Dimens.md))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(url, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
