package com.paperpig.maimaidata.ui.about

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.utils.toDp

abstract class Md3PreferenceFragmentCompat : PreferenceFragmentCompat() {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setDivider(null)
        setDividerHeight(0)
        listView.apply {
            clipToPadding = false
            setPadding(0, 4.toDp().toInt(), 0, 24.toDp().toInt())
        }
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        when (preference) {
            is ListPreference -> showMd3ListDialog(preference)
            is MultiSelectListPreference -> showMd3MultiSelectDialog(preference)
            is EditTextPreference -> showMd3EditTextDialog(preference)
            else -> super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun showMd3ListDialog(preference: ListPreference) {
        val entries = preference.entries ?: return
        val entryValues = preference.entryValues ?: return
        val checkedIndex = preference.findIndexOfValue(preference.value)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(preference.dialogTitle ?: preference.title)
            .setSingleChoiceItems(entries, checkedIndex) { dialog, which ->
                if (which in entryValues.indices) {
                    val newValue = entryValues[which].toString()
                    if (preference.callChangeListener(newValue)) {
                        preference.value = newValue
                    }
                }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    private fun showMd3MultiSelectDialog(preference: MultiSelectListPreference) {
        val entries = preference.entries ?: return
        val entryValues = preference.entryValues ?: return
        val selectedValues = preference.values.toMutableSet()
        val checkedItems = BooleanArray(entryValues.size) { index ->
            selectedValues.contains(entryValues[index].toString())
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(preference.dialogTitle ?: preference.title)
            .setMultiChoiceItems(entries, checkedItems) { _, which, isChecked ->
                val value = entryValues[which].toString()
                if (isChecked) {
                    selectedValues.add(value)
                } else {
                    selectedValues.remove(value)
                }
            }
            .setPositiveButton(R.string.common_confirm) { _, _ ->
                if (preference.callChangeListener(selectedValues)) {
                    preference.values = selectedValues
                }
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    private fun showMd3EditTextDialog(preference: EditTextPreference) {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_preference_edit_text_md3, null)
        val inputLayout =
            dialogView.findViewById<TextInputLayout>(R.id.preference_edit_input_layout)
        val editText = dialogView.findViewById<TextInputEditText>(R.id.preference_edit_text)

        inputLayout.hint = preference.title
        editText.setText(preference.text ?: "")
        editText.setSelection(editText.text?.length ?: 0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(preference.dialogTitle ?: preference.title)
            .setView(dialogView)
            .setPositiveButton(R.string.common_confirm) { _, _ ->
                val newValue = editText.text?.toString() ?: ""
                if (preference.callChangeListener(newValue)) {
                    preference.text = newValue
                }
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }
}
