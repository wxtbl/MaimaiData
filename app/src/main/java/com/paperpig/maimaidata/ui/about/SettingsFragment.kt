package com.paperpig.maimaidata.ui.about

import android.os.Bundle
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.utils.ThemeHelper
import com.paperpig.maimaidata.widgets.Settings

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings_preferences, rootKey)

        findPreference<EditTextPreference>("nickname")?.summaryProvider =
            EditTextPreference.SimpleSummaryProvider.getInstance()

        findPreference<ListPreference>(Settings.KEY_THEME_MODE)?.setOnPreferenceChangeListener { _, newValue ->
            val mode = newValue as? String ?: ThemeHelper.MODE_SYSTEM
            ThemeHelper.applyThemeMode(mode)
            true
        }

        findPreference<SwitchPreferenceCompat>(Settings.KEY_DYNAMIC_COLOR)?.apply {
            if (!ThemeHelper.isDynamicColorAvailable()) {
                isEnabled = false
                isChecked = false
                summary = getString(R.string.settings_dynamic_color_unavailable)
            } else {
                setOnPreferenceChangeListener { _, _ ->
                    // Recreate after SharedPreferences persists the new boolean value
                    view?.post { activity?.recreate() }
                    true
                }
            }
        }
    }
}
