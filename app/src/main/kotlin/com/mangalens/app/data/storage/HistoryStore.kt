package com.mangalens.app.data.storage

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.TranslatedPageRecord
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class HistoryStore(private val rootDir: File) {
    private val gson = Gson()
    private val listType = object : TypeToken<List<TranslatedPageRecord>>() {}.type
    private val lock = Any()

    private fun bookDir(bookId: String): File = File(rootDir, sanitizeDirName(bookId))
    private fun pagesJsonFile(bookId: String): File = File(bookDir(bookId), "pages.json")

    private fun sanitizeDirName(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return cleaned.ifBlank { "default" }
    }

    fun resolveImageFile(bookId: String, imageFileName: String): File {
        return File(bookDir(bookId), imageFileName)
    }

    fun loadPages(bookId: String): List<TranslatedPageRecord> = synchronized(lock) {
        loadPagesUnlocked(bookId)
    }

    private fun loadPagesUnlocked(bookId: String): List<TranslatedPageRecord> {
        val file = pagesJsonFile(bookId)
        if (!file.exists()) return emptyList()
        val parsed: List<TranslatedPageRecord>? = runCatching {
            gson.fromJson<List<TranslatedPageRecord>>(file.readText(Charsets.UTF_8), listType)
        }.getOrNull()
        return parsed.orEmpty().sortedBy { it.createdAtMillis }
    }

    fun loadPageCounts(bookIds: Collection<String>): Map<String, Int> = synchronized(lock) {
        val result = LinkedHashMap<String, Int>(bookIds.size)
        for (id in bookIds) {
            result[id] = loadPagesUnlocked(id).size
        }
        return result
    }

    fun saveNewPage(
        bookId: String,
        jpegBytes: ByteArray,
        isDoublePage: Boolean,
        pageSummary: String,
        bubbles: List<MangaBubble>,
        newGlossarySuggestions: List<GlossaryEntry>,
        createdAtMillis: Long = System.currentTimeMillis(),
        status: PageTranslationStatus = PageTranslationStatus.DONE,
        errorMessage: String? = null,
    ): TranslatedPageRecord = synchronized(lock) {
        val dir = bookDir(bookId)
        if (!dir.exists()) dir.mkdirs()

        val existing = loadPagesUnlocked(bookId)
        val monotonicTimestamp = if (existing.any { it.createdAtMillis == createdAtMillis }) {
            existing.maxOf { it.createdAtMillis } + 1L
        } else {
            createdAtMillis
        }

        val pageId = UUID.randomUUID().toString()
        val imageFileName = "$pageId.jpg"
        val imageFile = File(dir, imageFileName)
        writeBytesAtomic(imageFile, jpegBytes)

        val record = TranslatedPageRecord(
            id = pageId,
            bookId = bookId,
            imageFileName = imageFileName,
            createdAtMillis = monotonicTimestamp,
            isDoublePage = isDoublePage,
            pageSummary = pageSummary,
            bubbles = bubbles,
            newGlossarySuggestions = newGlossarySuggestions,
            status = status,
            errorMessage = errorMessage,
        )

        val updated = (existing + record).sortedBy { it.createdAtMillis }
        writeJsonAtomic(pagesJsonFile(bookId), updated)
        return record
    }

    fun updatePageTranslation(
        bookId: String,
        pageId: String,
        pageSummary: String,
        bubbles: List<MangaBubble>,
        newGlossarySuggestions: List<GlossaryEntry>,
    ): TranslatedPageRecord? = synchronized(lock) {
        val existing = loadPagesUnlocked(bookId)
        var updatedRecord: TranslatedPageRecord? = null
        val nextList = existing.map { record ->
            if (record.id == pageId) {
                val next = record.copy(
                    pageSummary = pageSummary,
                    bubbles = bubbles,
                    newGlossarySuggestions = newGlossarySuggestions,
                    status = PageTranslationStatus.DONE,
                    errorMessage = null,
                )
                updatedRecord = next
                next
            } else {
                record
            }
        }
        if (updatedRecord != null) {
            writeJsonAtomic(pagesJsonFile(bookId), nextList)
        }
        return updatedRecord
    }

    fun updatePageStatus(
        bookId: String,
        pageId: String,
        status: PageTranslationStatus,
        errorMessage: String? = null,
    ): TranslatedPageRecord? = synchronized(lock) {
        val existing = loadPagesUnlocked(bookId)
        var updatedRecord: TranslatedPageRecord? = null
        val nextList = existing.map { record ->
            if (record.id == pageId) {
                val next = record.copy(
                    status = status,
                    errorMessage = errorMessage,
                )
                updatedRecord = next
                next
            } else {
                record
            }
        }
        if (updatedRecord != null) {
            writeJsonAtomic(pagesJsonFile(bookId), nextList)
        }
        return updatedRecord
    }

    fun saveStudyBreakdown(
        bookId: String,
        pageId: String,
        bubbleId: Int,
        breakdown: SentenceStudyBreakdown,
    ): TranslatedPageRecord? = synchronized(lock) {
        val existing = loadPagesUnlocked(bookId)
        var updatedRecord: TranslatedPageRecord? = null
        val nextList = existing.map { record ->
            if (record.id == pageId) {
                val nextBreakdowns = record.studyBreakdowns.orEmpty() + (bubbleId.toString() to breakdown)
                val next = record.copy(studyBreakdowns = nextBreakdowns)
                updatedRecord = next
                next
            } else {
                record
            }
        }
        if (updatedRecord != null) {
            writeJsonAtomic(pagesJsonFile(bookId), nextList)
        }
        return updatedRecord
    }

    fun resetStuckTranslatingPages(bookId: String): List<TranslatedPageRecord> = synchronized(lock) {
        val existing = loadPagesUnlocked(bookId)
        var changed = false
        val nextList = existing.map { record ->
            when (record.effectiveStatus) {
                PageTranslationStatus.PENDING,
                PageTranslationStatus.TRANSLATING,
                -> {
                    changed = true
                    record.copy(
                        status = PageTranslationStatus.FAILED,
                        errorMessage = "上次翻譯中斷，請點擊重試",
                    )
                }
                else -> record
            }
        }
        if (changed) {
            writeJsonAtomic(pagesJsonFile(bookId), nextList)
        }
        return nextList
    }

    fun deletePage(bookId: String, pageId: String): List<TranslatedPageRecord> = synchronized(lock) {
        val existing = loadPagesUnlocked(bookId)
        val target = existing.firstOrNull { it.id == pageId }
        if (target != null) {
            val img = resolveImageFile(bookId, target.imageFileName)
            if (img.exists()) img.delete()
        }
        val remaining = existing.filterNot { it.id == pageId }
        writeJsonAtomic(pagesJsonFile(bookId), remaining)
        return remaining
    }

    fun deleteAllPagesForBook(bookId: String) = synchronized(lock) {
        val dir = bookDir(bookId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun writeJsonAtomic(file: File, data: Any) {
        val bytes = gson.toJson(data).toByteArray(Charsets.UTF_8)
        writeBytesAtomic(file, bytes)
    }

    private fun writeBytesAtomic(file: File, bytes: ByteArray) {
        file.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }
        val tmp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            file.writeBytes(bytes)
            tmp.delete()
        }
    }
}
