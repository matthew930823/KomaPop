package com.mangalens.app.data.storage

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mangalens.app.data.model.SavedVocabCard
import java.io.File
import java.io.FileOutputStream

class VocabStore(private val filesDir: File) {
    private val gson = Gson()
    private val listType = object : TypeToken<List<SavedVocabCard>>() {}.type
    private val lock = Any()
    private val vocabFile get() = File(filesDir, "vocab_notebook.json")

    fun loadAll(): List<SavedVocabCard> = synchronized(lock) {
        loadAllUnlocked()
    }

    private fun loadAllUnlocked(): List<SavedVocabCard> {
        if (!vocabFile.exists()) return emptyList()
        val parsed: List<SavedVocabCard>? = runCatching {
            gson.fromJson<List<SavedVocabCard>>(vocabFile.readText(Charsets.UTF_8), listType)
        }.getOrNull()
        return parsed.orEmpty().sortedByDescending { it.createdAtMillis }
    }

    /**
     * Toggles saving a vocab card using dedupKey(surface, baseForm, reading).
     * Returns (updatedListNewestFirst, isNowSaved).
     */
    fun toggleSave(card: SavedVocabCard): Pair<List<SavedVocabCard>, Boolean> = synchronized(lock) {
        val current = loadAllUnlocked()
        val key = dedupKey(card.surface, card.baseForm, card.reading)
        val existingIdx = current.indexOfFirst {
            dedupKey(it.surface, it.baseForm, it.reading) == key
        }
        val (next, saved) = if (existingIdx >= 0) {
            current.filterIndexed { idx, _ -> idx != existingIdx } to false
        } else {
            (listOf(card) + current).sortedByDescending { it.createdAtMillis } to true
        }
        writeJsonAtomic(vocabFile, next)
        next to saved
    }

    fun delete(cardId: String): List<SavedVocabCard> = synchronized(lock) {
        val remaining = loadAllUnlocked().filterNot { it.id == cardId }
        writeJsonAtomic(vocabFile, remaining)
        remaining
    }

    fun clearAll(): List<SavedVocabCard> = synchronized(lock) {
        writeJsonAtomic(vocabFile, emptyList<SavedVocabCard>())
        emptyList()
    }

    private fun writeJsonAtomic(file: File, data: Any) {
        file.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }
        val bytes = gson.toJson(data).toByteArray(Charsets.UTF_8)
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

    companion object {
        fun dedupKey(surface: String, baseForm: String, reading: String): String {
            val word = baseForm.ifBlank { surface }.trim()
            return "$word|${reading.trim()}"
        }
    }
}
