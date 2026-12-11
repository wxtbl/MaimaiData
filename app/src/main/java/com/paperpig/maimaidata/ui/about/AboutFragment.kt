package com.paperpig.maimaidata.ui.about

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.preference.Preference
import com.paperpig.maimaidata.BuildConfig
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.utils.GitHubUpdateManager
import com.paperpig.maimaidata.utils.SpUtil
import io.reactivex.disposables.Disposable
import java.text.SimpleDateFormat
import java.util.Locale

class AboutFragment : Md3PreferenceFragmentCompat() {
    companion object {
        const val PROJECT_URL = "https://github.com/wxtbl/MaimaiData"
        const val UPSTREAM_URL = "https://github.com/PaperPig/MaimaiData"
        const val FEEDBACK_URL = "https://github.com/wxtbl/MaimaiData/issues"
    }

    private var updateDisposable: Disposable? = null

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.abot_preferences, rootKey)

        findPreference<Preference>("version")?.summary = BuildConfig.VERSION_NAME
        findPreference<Preference>("check_update")?.apply {
            summary = getString(R.string.settings_auto_check_update_summary)
            setOnPreferenceClickListener {
                updateDisposable?.dispose()
                updateDisposable = GitHubUpdateManager.checkUpdate(
                    activity = requireActivity(),
                    manual = true
                )
                true
            }
        }
        findPreference<Preference>("base_data_version")?.summary = SpUtil.getDataVersion()
        findPreference<Preference>("last_time_update_chart_stats")?.summary =
            SpUtil.getLastUpdateChartStats().let {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(it)
            }
        findPreference<Preference>("project_url")?.apply {
            summary = PROJECT_URL
            setOnPreferenceClickListener {
                openUrl(PROJECT_URL)
                true
            }
        }
        findPreference<Preference>("forked_from")?.apply {
            summary = UPSTREAM_URL
            setOnPreferenceClickListener {
                openUrl(UPSTREAM_URL)
                true
            }
        }
        findPreference<Preference>("feedback")?.apply {
            summary = FEEDBACK_URL
            setOnPreferenceClickListener {
                openUrl(FEEDBACK_URL)
                true
            }
        }
    }

    override fun onDestroyView() {
        updateDisposable?.dispose()
        super.onDestroyView()
    }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(url)
        })
    }
}
