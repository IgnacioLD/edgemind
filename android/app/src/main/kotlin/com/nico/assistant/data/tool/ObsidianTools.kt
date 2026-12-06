package com.nico.assistant.data.tool

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Optional access to the user's Obsidian vault at /sdcard/Obsidian (off unless enabled in
// Settings). Notes are addressed by spoken name, never by path, and nothing here can overwrite
// existing text: the only write is an append.
@Singleton
class ObsidianTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
) {
    fun appendNote(note: String, text: String): String {
        if (!hasStorageAccess()) return lang.text(R.string.perm_storage)
        val vault = File(Environment.getExternalStorageDirectory(), "Obsidian").apply { mkdirs() }
        // A new note lands in the vault root. The name is spoken text, so strip path separators.
        val file = find(vault, note) ?: File(vault, note.replace(Regex("[/\\\\:]"), " ").trim() + ".md")
        val separator = if (file.length() > 0) "\n" else ""
        file.appendText(separator + text + "\n", Charsets.UTF_8)
        return lang.text(R.string.tool_note_added, file.nameWithoutExtension)
    }

    fun readNote(note: String): String {
        if (!hasStorageAccess()) return lang.text(R.string.perm_storage)
        val file = find(File(Environment.getExternalStorageDirectory(), "Obsidian"), note)
            ?: return lang.text(R.string.tool_note_missing, note)
        val text = file.bufferedReader(Charsets.UTF_8).use { reader ->
            CharArray(MAX_SPOKEN_CHARS).let { String(it, 0, reader.read(it).coerceAtLeast(0)) }
        }.trim()
        return if (text.isEmpty()) lang.text(R.string.tool_note_empty, file.nameWithoutExtension) else text
    }

    // Dot-directories (.stversions, .trash, .git, .obsidian) are skipped: Syncthing's version
    // folder alone can hold thousands of stale copies that would win the match.
    private fun find(vault: File, name: String): File? {
        val notes = vault.walkTopDown()
            .onEnter { it == vault || !it.name.startsWith(".") }
            .filter { it.isFile && it.extension.equals("md", ignoreCase = true) }
            .toList()
        return bestMatch(notes, name) { it.nameWithoutExtension }
    }

    private fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private companion object {
        const val MAX_SPOKEN_CHARS = 800
    }
}
