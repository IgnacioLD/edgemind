// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

// The language Nico answers in. The app language is the device language when it is supported,
// English otherwise; a request in another supported language is answered in that language.
// Everything the assistant says comes from string resources resolved here, because the router
// model only picks a tool and never writes prose.
@Singleton
class AppLanguage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("nico_language", Context.MODE_PRIVATE)

    private val _tag = MutableStateFlow(
        prefs.getString(KEY, null) ?: Locale.getDefault().language.takeIf { it in SUPPORTED } ?: "en",
    )
    val tag: StateFlow<String> = _tag.asStateFlow()

    // Language of the last request, when it could be told; replies and the voice follow it.
    @Volatile private var heard: String? = null
    private val words: Map<String, FloatArray> by lazy {
        context.assets.open("langid.tsv").bufferedReader().useLines(::parseLanguageTable)
    }

    val replyTag: String get() = heard ?: _tag.value
    val locale: Locale get() = Locale.forLanguageTag(replyTag)

    fun follow(request: String) {
        heard = detectLanguage(words, request, _tag.value)
        Timber.i("Reply language: $replyTag")
    }

    fun set(tag: String) {
        require(tag in SUPPORTED) { "Unsupported language $tag" }
        prefs.edit().putString(KEY, tag).apply()
        _tag.value = tag
    }

    fun text(@StringRes id: Int, vararg args: Any): String = localized().getString(id, *args)

    fun plural(@PluralsRes id: Int, count: Int): String =
        localized().resources.getQuantityString(id, count, count)

    private fun localized(): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })

    companion object {
        val SUPPORTED = listOf("en", "es", "pt", "fr", "de", "it")
        private const val KEY = "language"
    }
}

internal fun parseLanguageTable(lines: Sequence<String>): Map<String, FloatArray> =
    lines.associate { line ->
        val cells = line.split('\t')
        cells[0] to FloatArray(cells.size - 1) { cells[it + 1].toFloat() }
    }

// Sums each word's log-probability per language (table built by finetune/gen/langid.py, columns in
// AppLanguage.SUPPORTED order). Returns null when no word is known, so the caller keeps its default.
internal fun detectLanguage(table: Map<String, FloatArray>, text: String, preferred: String): String? {
    val score = FloatArray(AppLanguage.SUPPORTED.size)
    var known = 0
    for (word in Regex("\\p{L}+").findAll(text.lowercase()).map { it.value }) {
        val row = table[word] ?: continue
        known++
        for (i in score.indices) score[i] += row[i]
    }
    if (known == 0) return null
    // Spanish/Portuguese/Italian share short commands word for word; lean to the app language.
    AppLanguage.SUPPORTED.indexOf(preferred).takeIf { it >= 0 }?.let { score[it] += PREFERRED_BONUS }
    return AppLanguage.SUPPORTED[score.indices.maxBy { score[it] }]
}

private const val PREFERRED_BONUS = 1.5f
