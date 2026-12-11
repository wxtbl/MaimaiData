package com.paperpig.maimaidata.ui.about

import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivitySettingsBinding
import com.paperpig.maimaidata.utils.setupEdgeToEdge

class SettingsActivity : AppCompatActivity(),
    PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    private lateinit var binding: ActivitySettingsBinding

    private val fragmentLifecycleCallbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
            if (f.id == R.id.about_container) {
                updateToolbarTitle(f)
            }
        }
    }

    private val backStackListener = object : FragmentManager.OnBackStackChangedListener {
        override fun onBackStackChanged() {
            updateToolbarTitle()
        }

        override fun onBackStackChangeCommitted(fragment: Fragment, pop: Boolean) {
            updateToolbarTitle()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(
            topInsetView = binding.appBarLayout,
            bottomInsetView = binding.aboutContainer
        )

        setSupportActionBar(binding.toolbarLayout.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        supportFragmentManager.registerFragmentLifecycleCallbacks(fragmentLifecycleCallbacks, false)
        supportFragmentManager.addOnBackStackChangedListener(backStackListener)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.about_container, SettingsFragment())
                .commit()
        }

        updateToolbarTitle()
    }

    override fun onDestroy() {
        supportFragmentManager.unregisterFragmentLifecycleCallbacks(fragmentLifecycleCallbacks)
        supportFragmentManager.removeOnBackStackChangedListener(backStackListener)
        super.onDestroy()
    }

    private fun updateToolbarTitle(
        fragment: Fragment? = supportFragmentManager.findFragmentById(R.id.about_container)
    ) {
        val titleRes = when (fragment) {
            is AboutFragment -> R.string.about
            is SettingsFragment -> R.string.settings
            else -> if (supportFragmentManager.backStackEntryCount == 0) {
                R.string.settings
            } else {
                R.string.about
            }
        }
        supportActionBar?.setTitle(titleRes)
        binding.toolbarLayout.toolbar.setTitle(titleRes)
    }

    override fun onPreferenceStartFragment(
        caller: PreferenceFragmentCompat,
        pref: Preference
    ): Boolean {
        val fragmentName = pref.fragment ?: return false
        val fragment = supportFragmentManager.fragmentFactory.instantiate(classLoader, fragmentName)
        fragment.arguments = pref.extras
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(
                R.animator.md3_fragment_enter,
                R.animator.md3_fragment_exit,
                R.animator.md3_fragment_pop_enter,
                R.animator.md3_fragment_pop_exit
            )
            .replace(R.id.about_container, fragment)
            .addToBackStack(null)
            .commit()
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            if (supportFragmentManager.backStackEntryCount > 0) {
                supportFragmentManager.popBackStack()
            } else {
                finish()
            }
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
