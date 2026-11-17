package com.patronhubdevs.modernclock.data.repo

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.patronhubdevs.modernclock.core.audio.BuiltInSound
import com.patronhubdevs.modernclock.core.audio.SoundSelection
import com.patronhubdevs.modernclock.core.audio.SoundSynth
import com.patronhubdevs.modernclock.core.time.TimeProvider
import com.patronhubdevs.modernclock.core.time.ZoneCatalog
import com.patronhubdevs.modernclock.data.db.AlarmSoundEntity
import com.patronhubdevs.modernclock.data.db.ClockThemeEntity
import com.patronhubdevs.modernclock.data.db.SoundDao
import com.patronhubdevs.modernclock.data.db.ThemeDao
import com.patronhubdevs.modernclock.data.db.WorldClockDao
import com.patronhubdevs.modernclock.data.db.WorldClockEntity
import com.patronhubdevs.modernclock.widget.WidgetRefresher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

// ------------------------------------------------------------------------------------------ world clock

@Singleton
class WorldClockRepository @Inject constructor(private val dao: WorldClockDao, private val refresher: WidgetRefresher) {
    fun observeAll(): Flow<List<WorldClockEntity>> = dao.observeAll()

    suspend fun seedDefaultsIfEmpty() {
        if (dao.count() > 0) return
        listOf("UTC", "America/New_York", "Europe/London", "Asia/Tokyo").forEachIndexed { i, id -> add(id, order = i) }
    }

    /** Returns false when the zone is invalid or already present. */
    suspend fun add(zoneId: String, order: Int? = null): Boolean {
        if (runCatching { ZoneId.of(zoneId) }.isFailure) return false
        val entry = ZoneCatalog.entry(zoneId)
        val ok = dao.insert(WorldClockEntity(zoneId = zoneId, displayName = entry.city, sortOrder = order ?: (dao.maxOrder() + 1))) != -1L
        if (ok) refresher.request()
        return ok
    }

    suspend fun remove(id: Long) { dao.delete(id); refresher.request() }
    suspend fun setFavorite(id: Long, favorite: Boolean) { dao.setFavorite(id, favorite); refresher.request() }

    /** Persists the visible order of [orderedIds]. */
    suspend fun reorder(orderedIds: List<Long>) { orderedIds.forEachIndexed { i, id -> dao.setOrder(id, i) }; refresher.request() }
}

// ------------------------------------------------------------------------------------------ themes

@Singleton
class ThemeRepository @Inject constructor(private val dao: ThemeDao) {
    fun observeAll(): Flow<List<ClockThemeEntity>> = dao.observeAll()
    fun observeActive(): Flow<ClockThemeEntity?> = dao.observeActive()
    suspend fun active(): ClockThemeEntity? = dao.active()

    suspend fun seedPresetsIfEmpty() {
        if (dao.count() > 0) return
        PRESETS.forEach { dao.insert(it) }
        dao.allOnce().firstOrNull()?.let { dao.activate(it.id) }
    }

    suspend fun activate(id: Long) = dao.activate(id)

    /** Saves edits. Editing a preset forks it into a new custom theme so presets stay pristine. */
    suspend fun save(theme: ClockThemeEntity): Long {
        val id = if (theme.id == 0L || theme.isPreset) dao.insert(theme.copy(id = 0, isPreset = false, isActive = false)) else { dao.update(theme); theme.id }
        dao.activate(id)
        return id
    }

    suspend fun deleteCustom(id: Long) {
        val wasActive = dao.active()?.id == id
        dao.deleteCustom(id)
        if (wasActive) resetToDefault()
    }

    /** Restores every preset to its shipped values and activates the default one. Custom themes are kept. */
    suspend fun resetToDefault() {
        dao.deletePresets()
        PRESETS.forEach { dao.insert(it) }
        dao.allOnce().firstOrNull { it.isPreset }?.let { dao.activate(it.id) }
    }

    companion object {
        val PRESETS = listOf(
            ClockThemeEntity(name = "Midnight", face = "DIGITAL_BOLD", foregroundArgb = 0xFFFFFFFF, backgroundArgb = 0xFF000000, accentArgb = 0xFF7DD3FC, fontKey = "SANS", isPreset = true),
            ClockThemeEntity(name = "Amber Bedside", face = "DIGITAL_THIN", foregroundArgb = 0xFFFFB347, backgroundArgb = 0xFF000000, accentArgb = 0xFFFF8A00, fontKey = "CONDENSED", isPreset = true),
            ClockThemeEntity(name = "Terminal", face = "DIGITAL_BOLD", foregroundArgb = 0xFF4ADE80, backgroundArgb = 0xFF000000, accentArgb = 0xFF22C55E, fontKey = "MONO", animation = "NONE", isPreset = true),
            ClockThemeEntity(name = "Aurora", face = "DIGITAL_STACKED", foregroundArgb = 0xFFFFFFFF, backgroundArgb = 0xFF10233F, accentArgb = 0xFF5EEAD4, fontKey = "ROUNDED", background = "GRADIENT", isPreset = true),
            ClockThemeEntity(name = "Paper Dial", face = "ANALOG_CLASSIC", foregroundArgb = 0xFF1F1B16, backgroundArgb = 0xFFF5F2EA, accentArgb = 0xFFC2410C, fontKey = "SERIF", isPreset = true),
            ClockThemeEntity(name = "Minimal Dial", face = "ANALOG_MINIMAL", foregroundArgb = 0xFFE5E7EB, backgroundArgb = 0xFF000000, accentArgb = 0xFFF43F5E, fontKey = "SANS", isPreset = true),
            ClockThemeEntity(name = "Bar Dial", face = "ANALOG_BAR", foregroundArgb = 0xFFF8FAFC, backgroundArgb = 0xFF0B1220, accentArgb = 0xFFFACC15, fontKey = "SANS", background = "GRADIENT", isPreset = true),
        )
    }
}

// ------------------------------------------------------------------------------------------ sounds

data class SoundOption(val id: String, val name: String, val builtIn: Boolean, val available: Boolean = true)

sealed interface ResolvedSound {
    data class BuiltIn(val sound: BuiltInSound, val fellBack: Boolean) : ResolvedSound
    data class Custom(val uri: Uri) : ResolvedSound
}

class SoundImportException(message: String) : Exception(message)

@Singleton
class SoundRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SoundDao,
) {
    fun observeOptions(): Flow<List<SoundOption>> = dao.observeAll().map { custom ->
        BuiltInSound.entries.map { SoundOption(it.id, it.displayName, builtIn = true) } +
            custom.map { SoundOption(BuiltInSound.CUSTOM_PREFIX + it.id, it.name, builtIn = false, available = canRead(Uri.parse(it.uri))) }
    }

    /** Where the WAV for a built-in sound lives. Generated once, then reused (cache survives restarts). */
    suspend fun builtInFile(sound: BuiltInSound): File = withContext(Dispatchers.Default) {
        val dir = File(context.filesDir, "builtin_sounds").apply { mkdirs() }
        val f = File(dir, "${sound.key}_v1.wav")
        if (!f.exists() || f.length() < 100) {
            val tmp = File(dir, "${sound.key}.tmp")
            tmp.writeBytes(SoundSynth.wav(sound))
            if (!tmp.renameTo(f)) { f.writeBytes(tmp.readBytes()); tmp.delete() }
        }
        f
    }

    suspend fun resolve(soundId: String): ResolvedSound {
        val customs = dao.getAll().associateBy { it.id }
        val usable = SoundSelection.resolveId(soundId) { id -> customs[id]?.let { canRead(Uri.parse(it.uri)) } == true }
        BuiltInSound.fromId(usable)?.let { return ResolvedSound.BuiltIn(it, fellBack = usable != soundId) }
        val custom = BuiltInSound.customIdOf(usable)?.let { customs[it] }
        return if (custom != null) ResolvedSound.Custom(Uri.parse(custom.uri)) else ResolvedSound.BuiltIn(BuiltInSound.DEFAULT, true)
    }

    suspend fun displayName(soundId: String): String {
        BuiltInSound.fromId(soundId)?.let { return it.displayName }
        return BuiltInSound.customIdOf(soundId)?.let { dao.get(it)?.name } ?: BuiltInSound.DEFAULT.displayName
    }

    /** Imports a user-picked audio file (Storage Access Framework). Persists read access to the URI. */
    suspend fun import(uri: Uri): SoundOption = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        var name = "Imported sound"; var size = -1L
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        val mime = cr.getType(uri).orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        if (!(mime.startsWith("audio/") || mime == "application/ogg" || ext in SUPPORTED_EXT))
            throw SoundImportException("That file is not a supported audio format (use MP3, WAV, OGG, M4A, AAC or FLAC).")
        if (size > MAX_BYTES) throw SoundImportException("File is too large (max 30 MB).")

        val duration = readDuration(uri) ?: throw SoundImportException("This audio file could not be read or is corrupt.")
        try {
            cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Provider did not offer a persistable grant: the sound would stop working after a reboot.
            throw SoundImportException("This location does not allow permanent access. Pick the file via 'Browse' from Downloads or Files.")
        }
        dao.getAll().firstOrNull { it.uri == uri.toString() }?.let { return@withContext SoundOption(BuiltInSound.CUSTOM_PREFIX + it.id, it.name, false) }
        val id = dao.insert(AlarmSoundEntity(name = name.substringBeforeLast('.').take(60), uri = uri.toString(), mimeType = mime, durationMs = duration, addedAtEpochMs = System.currentTimeMillis()))
        SoundOption(BuiltInSound.CUSTOM_PREFIX + id, name.substringBeforeLast('.').take(60), builtIn = false)
    }

    suspend fun removeCustom(id: Long) = withContext(Dispatchers.IO) {
        dao.get(id)?.let { runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(it.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        dao.delete(id)
    }

    fun canRead(uri: Uri): Boolean = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    } catch (e: Exception) { false } // FileNotFound / Security / IllegalArgument: treated as missing

    private fun readDuration(uri: Uri): Long? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        } catch (e: Exception) { null } finally { runCatching { r.release() } }
    }

    companion object {
        val SUPPORTED_EXT = setOf("mp3", "wav", "ogg", "oga", "opus", "m4a", "aac", "flac")
        const val MAX_BYTES = 30L * 1024 * 1024
    }
}
