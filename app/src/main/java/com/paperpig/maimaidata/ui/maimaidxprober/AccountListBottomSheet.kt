package com.paperpig.maimaidata.ui.maimaidxprober

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.FragmentAccountListBottomSheetBinding
import com.paperpig.maimaidata.utils.getThemeColor

class AccountListBottomSheet(
    private val accounts: List<String>,
    private val onAccountSelected: (String) -> Unit,
    private val onAccountDeleted: (String) -> Unit
) : BottomSheetDialogFragment() {

    private var deleteMode = false
    private lateinit var binding: FragmentAccountListBottomSheetBinding
    private lateinit var accountAdapter: AccountAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAccountListBottomSheetBinding.inflate(layoutInflater, container, false)

        accountAdapter = AccountAdapter(
            accounts,
            onItemClick = { selected ->
                if (!deleteMode) {
                    onAccountSelected(selected)
                    dismiss()
                } else {
                    onAccountDeleted(selected)
                    dismiss()
                }
            },
        )

        binding.accountRecyclerView.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = accountAdapter
        }

        binding.deleteModeButton.setOnClickListener {
            deleteMode = !deleteMode
            accountAdapter.deleteMode = deleteMode
            binding.titleText.setText(
                if (deleteMode) R.string.delete_account_mode else R.string.selectAccount
            )
            val tint = requireContext().getThemeColor(
                if (deleteMode) androidx.appcompat.R.attr.colorError
                else com.google.android.material.R.attr.colorOnSurfaceVariant
            )
            binding.deleteModeButton.iconTint = ColorStateList.valueOf(tint)
        }

        return binding.root
    }
}
