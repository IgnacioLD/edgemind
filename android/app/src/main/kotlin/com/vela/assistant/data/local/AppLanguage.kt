// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.local

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

// The one language Vela listens, routes and speaks in. Defaults to the device language when it is
// supported, English otherwise. Everything the assistant says comes from string resources resolved
// here, because the router model only picks a tool and never writes prose.
@Singleton
class AppLanguage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("vela_language", Context.MODE_PRIVATE)

    private val _tag = MutableStateFlow(
        prefs.getString(KEY, null) ?: Locale.getDefault().language.takeIf { it in SUPPORTED } ?: "en",
    )
    val tag: StateFlow<String> = _tag.asStateFlow()

    val locale: Locale get() = Locale.forLanguageTag(_tag.value)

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
