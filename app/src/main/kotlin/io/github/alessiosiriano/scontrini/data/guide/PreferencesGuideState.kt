package io.github.alessiosiriano.scontrini.data.guide

import android.content.Context
import androidx.core.content.edit
import io.github.alessiosiriano.scontrini.domain.guide.GuideState

/** Kept in the app's preferences, outside the database and its backup: it is not the user's data. */
class PreferencesGuideState(
    context: Context,
) : GuideState {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    override val seen: Boolean get() = preferences.getBoolean(KEY_SEEN, false)

    override fun markSeen() = preferences.edit { putBoolean(KEY_SEEN, true) }

    private companion object {
        const val PREFERENCES = "guide"
        const val KEY_SEEN = "seen"
    }
}
