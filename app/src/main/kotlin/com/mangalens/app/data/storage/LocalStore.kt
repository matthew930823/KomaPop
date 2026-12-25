package com.mangalens.app.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.CaptureMode
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.OverlayDirectionPref
import com.mangalens.app.data.model.ReadingViewMode
import com.mangalens.app.data.router.DefaultModelCatalog
import com.mangalens.app.data.router.ModelConfig
import com.mangalens.app.data.router.ModelRuntimeState
import java.io.File
import java.io.FileOutputStream

class LocalStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val filesDir: File = context.applicationContext.filesDir
    private val gson = Gson()

    private val booksFile get() = File(filesDir, "books.json")
    private val modelsFile get() = File(filesDir, "model_configs.json")
    private val modelStatesFile get() = File(filesDir, "model_runtime_state.json")

    fun loadPreferences(): AppPreferences {
        val defaultViewName = prefs.getString(KEY_DEFAULT_VIEW_MODE, ReadingViewMode.OVERLAY.name)
        val overlayDirName = prefs.getString(KEY_OVERLAY_DIRECTION, OverlayDirectionPref.FOLLOW_ORIGINAL.name)
        val captureModeName = prefs.getString(KEY_CAPTURE_MODE, CaptureMode.SINGLE.name)
        return AppPreferences(
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            defaultViewMode = runCatching { ReadingViewMode.valueOf(defaultViewName ?: "") }
                .getOrDefault(ReadingViewMode.OVERLAY),
            overlayDirection = runCatching { OverlayDirectionPref.valueOf(overlayDirName ?: "") }
                .getOrDefault(OverlayDirectionPref.FOLLOW_ORIGINAL),
            volumeKeyShutter = prefs.getBoolean(KEY_VOLUME_SHUTTER, true),
            showSfxBadges = prefs.getBoolean(KEY_SHOW_SFX, true),
            enhanceLowLight = prefs.getBoolean(KEY_ENHANCE_LOW_LIGHT, true),
            doublePageMode = prefs.getBoolean(KEY_DOUBLE_PAGE, false),
            captureMode = runCatching { CaptureMode.valueOf(captureModeName ?: "") }
                .getOrDefault(CaptureMode.SINGLE),
            activeBookId = prefs.getString(KEY_ACTIVE_BOOK_ID, AppPreferences.DEFAULT_BOOK_ID)
                ?: AppPreferences.DEFAULT_BOOK_ID,
        )
    }

    fun savePreferences(appPrefs: AppPreferences) {
        prefs.edit()
            .putString(KEY_API_KEY, appPrefs.apiKey.trim())
            .putString(KEY_DEFAULT_VIEW_MODE, appPrefs.defaultViewMode.name)
            .putString(KEY_OVERLAY_DIRECTION, appPrefs.overlayDirection.name)
            .putBoolean(KEY_VOLUME_SHUTTER, appPrefs.volumeKeyShutter)
            .putBoolean(KEY_SHOW_SFX, appPrefs.showSfxBadges)
            .putBoolean(KEY_ENHANCE_LOW_LIGHT, appPrefs.enhanceLowLight)
            .putBoolean(KEY_DOUBLE_PAGE, appPrefs.doublePageMode)
            .putString(KEY_CAPTURE_MODE, appPrefs.captureMode.name)
            .putString(KEY_ACTIVE_BOOK_ID, appPrefs.activeBookId)
            .apply()
    }

    fun loadBooks(): List<MangaBook> {
        val type = object : TypeToken<List<MangaBook>>() {}.type
        val parsed: List<MangaBook>? = readJsonAtomic(booksFile, type)
        if (parsed.isNullOrEmpty()) {
            val seeded = listOf(defaultBook())
            saveBooks(seeded)
            return seeded
        }
        return if (parsed.none { it.id == AppPreferences.DEFAULT_BOOK_ID }) {
            listOf(defaultBook()) + parsed
        } else {
            parsed
        }
    }

    fun saveBooks(books: List<MangaBook>) {
        writeJsonAtomic(booksFile, books)
    }

    fun appendPageSummary(books: List<MangaBook>, bookId: String, summary: String): List<MangaBook> {
        val trimmed = summary.trim()
        if (trimmed.isEmpty()) return books
        val updated = books.map { book ->
            if (book.id == bookId) {
                val nextSummaries = (book.recentSummaries + trimmed).takeLast(MAX_RECENT_SUMMARIES)
                book.copy(
                    recentSummaries = nextSummaries,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } else {
                book
            }
        }
        saveBooks(updated)
        return updated
    }

    fun mergeGlossaryEntries(
        books: List<MangaBook>,
        bookId: String,
        newEntries: List<GlossaryEntry>,
    ): List<MangaBook> {
        if (newEntries.isEmpty()) return books
        val updated = books.map { book ->
            if (book.id == bookId) {
                val existingMap = LinkedHashMap<String, GlossaryEntry>()
                book.glossary.forEach { existingMap[it.original.trim()] = it }
                newEntries.forEach { entry ->
                    val key = entry.original.trim()
                    if (key.isNotEmpty() && entry.translated.trim().isNotEmpty()) {
                        existingMap[key] = entry.copy(
                            original = key,
                            translated = entry.translated.trim(),
                            note = entry.note.trim(),
                        )
                    }
                }
                book.copy(
                    glossary = existingMap.values.toList(),
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } else {
                book
            }
        }
        saveBooks(updated)
        return updated
    }

    fun hasAskedNotificationPermission(): Boolean =
        prefs.getBoolean(KEY_ASKED_NOTIF_PERM, false)

    fun markNotificationPermissionAsked() {
        prefs.edit().putBoolean(KEY_ASKED_NOTIF_PERM, true).apply()
    }

    fun loadModelConfigs(): List<ModelConfig> {
        val type = object : TypeToken<List<ModelConfig>>() {}.type
        val parsed: List<ModelConfig>? = readJsonAtomic(modelsFile, type)
        val savedVersion = prefs.getInt(KEY_MODEL_CATALOG_VERSION, 1)
        if (parsed.isNullOrEmpty()) {
            val defaults = DefaultModelCatalog.defaultModels
            saveModelConfigs(defaults)
            prefs.edit().putInt(KEY_MODEL_CATALOG_VERSION, CURRENT_MODEL_CATALOG_VERSION).apply()
            return defaults
        }
        if (savedVersion < CURRENT_MODEL_CATALOG_VERSION) {
            val enabledById = parsed.associate { it.id to it.enabled }
            val migratedDefaults = DefaultModelCatalog.defaultModels.map { cfg ->
                cfg.copy(enabled = enabledById[cfg.id] ?: cfg.enabled)
            }
            val defaultIds = migratedDefaults.map { it.id }.toSet()
            val customs = parsed.filter { it.isCustom && it.id !in defaultIds }
            val migrated = migratedDefaults + customs
            saveModelConfigs(migrated)
            prefs.edit().putInt(KEY_MODEL_CATALOG_VERSION, CURRENT_MODEL_CATALOG_VERSION).apply()
            return migrated
        }
        return parsed
    }

    fun saveModelConfigs(configs: List<ModelConfig>) {
        writeJsonAtomic(modelsFile, configs)
    }

    fun loadModelStates(): Map<String, ModelRuntimeState> {
        val type = object : TypeToken<Map<String, ModelRuntimeState>>() {}.type
        return readJsonAtomic<Map<String, ModelRuntimeState>>(modelStatesFile, type) ?: emptyMap()
    }

    fun saveModelStates(states: Map<String, ModelRuntimeState>) {
        writeJsonAtomic(modelStatesFile, states)
    }

    private fun <T> readJsonAtomic(file: File, type: java.lang.reflect.Type): T? {
        if (!file.exists()) return null
        return runCatching {
            file.readText(Charsets.UTF_8).let { json ->
                gson.fromJson<T>(json, type)
            }
        }.getOrNull()
    }

    private fun writeJsonAtomic(file: File, data: Any) {
        runCatching {
            if (!filesDir.exists()) filesDir.mkdirs()
            val tmpFile = File(filesDir, "${file.name}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                fos.write(gson.toJson(data).toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
            if (!tmpFile.renameTo(file)) {
                file.writeText(gson.toJson(data), Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private fun defaultBook(): MangaBook = MangaBook(
        id = AppPreferences.DEFAULT_BOOK_ID,
        title = "快速閱讀（未分類）",
    )

    companion object {
        private const val PREFS_NAME = "mangalens_prefs"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_DEFAULT_VIEW_MODE = "default_view_mode"
        private const val KEY_OVERLAY_DIRECTION = "overlay_direction"
        private const val KEY_VOLUME_SHUTTER = "volume_shutter"
        private const val KEY_SHOW_SFX = "show_sfx"
        private const val KEY_ENHANCE_LOW_LIGHT = "enhance_low_light"
        private const val KEY_DOUBLE_PAGE = "double_page"
        private const val KEY_CAPTURE_MODE = "capture_mode"
        private const val KEY_ACTIVE_BOOK_ID = "active_book_id"
        private const val KEY_ASKED_NOTIF_PERM = "asked_notif_perm"
        private const val KEY_MODEL_CATALOG_VERSION = "model_catalog_version"
        private const val CURRENT_MODEL_CATALOG_VERSION = 3
        private const val MAX_RECENT_SUMMARIES = 3
    }
}
