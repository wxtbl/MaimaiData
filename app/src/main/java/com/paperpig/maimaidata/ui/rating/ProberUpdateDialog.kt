package com.paperpig.maimaidata.ui.rating

import android.content.Context
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.paperpig.maimaidata.databinding.DialogProberUpdateBinding

class ProberUpdateDialog(context: Context) : BottomSheetDialog(context) {
    private val binding: DialogProberUpdateBinding =
        DialogProberUpdateBinding.inflate(layoutInflater)

    init {
        setContentView(binding.root)
        setCanceledOnTouchOutside(true)
        setCancelable(true)
    }

    fun clearText() {
        binding.proberUpdateStatusText.text = ""
    }

    fun appendText(text: String) {
        binding.proberUpdateStatusText.append(text)
    }

    override fun show() {
        super.show()
        binding.proberUpdateStatusScroll.post {
            binding.proberUpdateStatusScroll.scrollTo(0, binding.proberUpdateStatusText.bottom)
        }
    }
}
