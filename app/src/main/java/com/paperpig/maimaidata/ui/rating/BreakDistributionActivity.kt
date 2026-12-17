package com.paperpig.maimaidata.ui.rating

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivityBreakDistributionBinding
import com.paperpig.maimaidata.databinding.ViewJudgmentLossBinding
import com.paperpig.maimaidata.model.DxJudgmentLoss
import com.paperpig.maimaidata.ui.bindLoss
import com.paperpig.maimaidata.utils.getThemeColor
import com.paperpig.maimaidata.utils.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class BreakDistributionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityBreakDistributionBinding

    private val noteLabels = listOf(
        R.string.tap,
        R.string.hold,
        R.string.slide,
        R.string.touch,
        R.string._break
    )
    private val inputLabels = listOf(
        R.string.break_count_label,
        R.string.perfect,
        R.string.great,
        R.string.good,
        R.string.miss
    )

    private lateinit var inputs: List<List<EditText?>>
    private var calculation: Job? = null
    private var results: Iterator<BreakDistributionCalculator.Distribution>? = null
    private var displayedResults = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBreakDistributionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(topInsetView = binding.appBarLayout)
        val initialScrollBottom = binding.breakScroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.breakScroll) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
            )
            v.updatePadding(bottom = initialScrollBottom + bars.bottom)
            insets
        }

        setSupportActionBar(binding.toolbarLayout.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
            setTitle(R.string.break_distribution)
        }

        val savedInputs = savedInstanceState?.getStringArrayList(STATE_INPUTS).orEmpty().iterator()
        addRow(
            binding.judgments,
            listOf(
                R.string.break_note_type_label,
                R.string.break_count_label,
                R.string.break_perfect_short,
                R.string.break_great_short,
                R.string.break_good_short,
                R.string.break_miss_short
            ).map { cell(getString(it), heading = true) },
            firstWeight = 1.4f,
            heading = true
        )

        val onSurfaceColor = getThemeColor(com.google.android.material.R.attr.colorOnSurface)
        val hintColor = getThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
        inputs = noteLabels.mapIndexed { row, label ->
            val note = getString(label)
            val fields = inputLabels.mapIndexed { column, input ->
                if (column == 1 && row != noteLabels.lastIndex) {
                    null
                } else {
                    EditText(this).apply {
                        inputType = InputType.TYPE_CLASS_NUMBER
                        isSingleLine = true
                        gravity = Gravity.CENTER
                        textSize = 14f
                        hint = "0"
                        setTextColor(onSurfaceColor)
                        setHintTextColor(hintColor)
                        contentDescription = getString(
                            R.string.break_input_label,
                            note,
                            getString(input)
                        )
                        setPadding(0, 0, 0, 0)
                        minimumHeight = dp(46)
                        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                        if (savedInputs.hasNext()) setText(savedInputs.next())
                    }
                }
            }
            addDivider(binding.judgments)
            addRow(
                binding.judgments,
                listOf(cell(note, bold = true)) + fields.map { it ?: cell("—") },
                firstWeight = 1.4f,
                striped = row % 2 == 1
            )
            fields
        }

        binding.target.setText(savedInstanceState?.getString(STATE_TARGET))
        binding.target.isSaveEnabled = false

        for (row in inputs) {
            row.forEach { input -> input?.doAfterTextChanged { clearResults() } }
        }
        binding.target.doAfterTextChanged {
            binding.targetLayout.error = null
            clearResults()
        }
        binding.target.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                calculate()
                true
            } else {
                false
            }
        }

        binding.showJudgmentLoss.setOnClickListener { showJudgmentLoss() }
        binding.calculateBreak.setOnClickListener { calculate() }
        binding.moreDistributions.setOnClickListener { appendResults() }

        if (savedInstanceState?.getBoolean(STATE_CALCULATED) == true) {
            calculate()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(
            STATE_INPUTS,
            ArrayList(inputs.flatten().filterNotNull().map { it.text.toString() })
        )
        outState.putString(STATE_TARGET, binding.target.text?.toString().orEmpty())
        outState.putBoolean(STATE_CALCULATED, calculation != null || results != null)
    }

    private fun calculate() {
        clearResults()
        val judgments = readJudgments() ?: return
        val targetText = binding.target.text?.toString()?.trim().orEmpty()
        val target = targetText.replace(',', '.').toDoubleOrNull()
        if (targetText.isNotEmpty() && (target == null || target !in 0.0..101.0)) {
            binding.targetLayout.error = getString(R.string.break_target_error)
            return
        }
        hideKeyboard()
        binding.breakStatus.setText(R.string.break_calculating)
        binding.breakStatus.isVisible = true
        binding.calculateBreak.isEnabled = false
        calculation = lifecycleScope.launch {
            results = withContext(Dispatchers.Default) {
                BreakDistributionCalculator.calculate(judgments, target)
            }
            calculation = null
            binding.calculateBreak.isEnabled = true
            appendResults()
        }
    }

    private fun readJudgments(): List<BreakDistributionCalculator.Judgments>? {
        return inputs.mapIndexed { row, fields ->
            val counts = fields.map { readCount(it) ?: return null }
            val judgments = BreakDistributionCalculator.Judgments(
                counts[0], counts[1], counts[2], counts[3], counts[4]
            )
            val error = when {
                !judgments.isValid -> getString(R.string.break_count_error, getString(noteLabels[row]))
                row == inputs.lastIndex && judgments.total == 0 -> getString(R.string.break_total_error)
                else -> null
            }
            if (error != null) {
                fields[0]?.error = error
                fields[0]?.requestFocus()
                return null
            }
            judgments
        }
    }

    private fun readCount(field: EditText?): Int? {
        val value = field?.text?.toString()?.trim().orEmpty()
        if (value.isEmpty()) return 0
        val count = value.toIntOrNull()?.takeIf { it >= 0 }
        if (count == null) {
            field?.error = getString(R.string.break_number_error)
            field?.requestFocus()
        }
        return count
    }

    private fun showJudgmentLoss() {
        val totals = inputs.map { readCount(it.first()) ?: return }
        val loss = DxJudgmentLoss(totals)
        if (loss.weightedTotal == 0L) {
            inputs.first().first()?.apply {
                error = getString(R.string.break_note_total_error)
                requestFocus()
            }
            return
        }

        hideKeyboard()
        val scroll = ScrollView(this).apply {
            setPadding(dp(20), dp(4), dp(20), dp(8))
        }
        ViewJudgmentLossBinding.inflate(layoutInflater, scroll, true).bindLoss(loss)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.break_judgment_loss_title)
            .setView(scroll)
            .setPositiveButton(R.string.common_confirm, null)
            .show()
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.root.windowToken, 0)
        currentFocus?.clearFocus()
    }

    private fun clearResults() {
        calculation?.cancel()
        calculation = null
        results = null
        displayedResults = 0
        binding.distributions.removeAllViews()
        binding.distributionsCard.isVisible = false
        binding.breakStatus.isVisible = false
        binding.moreDistributions.isVisible = false
        binding.calculateBreak.isEnabled = true
    }

    private fun appendResults() {
        val iterator = results ?: return
        if (displayedResults == 0 && iterator.hasNext()) {
            binding.distributionsCard.isVisible = true
            addRow(
                binding.distributions,
                listOf(
                    R.string.achievement,
                    R.string.down50,
                    R.string.down100,
                    R.string.break_great_2000,
                    R.string.break_great_1500,
                    R.string.break_great_1250
                ).map { cell(getString(it), heading = true) },
                firstWeight = 2.25f,
                heading = true
            )
        }
        repeat(10) {
            if (iterator.hasNext()) {
                val result = iterator.next()
                val achievement = getString(R.string.break_result_achievement, result.achievement)
                val counts = listOf(
                    result.down50,
                    result.down100,
                    result.great2000,
                    result.great1500,
                    result.great1250
                )
                addDivider(binding.distributions)
                addRow(
                    binding.distributions,
                    listOf(cell(achievement)) + counts.map { cell(it.toString()) },
                    firstWeight = 2.25f,
                    striped = displayedResults % 2 == 1
                )
                displayedResults++
            }
        }
        binding.breakStatus.text = if (displayedResults == 0) {
            getString(R.string.break_no_results)
        } else {
            getString(R.string.break_result_count, displayedResults)
        }
        binding.moreDistributions.isVisible = iterator.hasNext()
    }

    private fun addDivider(table: LinearLayout) {
        val divider = View(this).apply {
            setBackgroundColor(getThemeColor(com.google.android.material.R.attr.colorOutlineVariant))
        }
        table.addView(
            divider,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
        )
    }

    private fun addRow(
        table: LinearLayout,
        cells: List<View>,
        firstWeight: Float,
        heading: Boolean = false,
        striped: Boolean = false
    ) {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            when {
                heading -> setBackgroundColor(
                    getThemeColor(com.google.android.material.R.attr.colorSurfaceContainerHigh)
                )

                striped -> setBackgroundColor(
                    getThemeColor(com.google.android.material.R.attr.colorSurfaceContainerLow)
                )
            }
        }
        val cellHeight = if (heading) {
            LinearLayout.LayoutParams.MATCH_PARENT
        } else {
            LinearLayout.LayoutParams.WRAP_CONTENT
        }
        cells.forEachIndexed { index, view ->
            row.addView(
                view,
                LinearLayout.LayoutParams(0, cellHeight, if (index == 0) firstWeight else 1f)
            )
        }
        table.addView(
            row,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun cell(value: String, heading: Boolean = false, bold: Boolean = false) =
        TextView(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(8), dp(2), dp(8))
            text = value
            setTextAppearance(
                if (heading || bold) {
                    com.google.android.material.R.style.TextAppearance_Material3_LabelSmall
                } else {
                    com.google.android.material.R.style.TextAppearance_Material3_BodySmall
                }
            )
            setTextColor(
                getThemeColor(
                    if (heading) com.google.android.material.R.attr.colorOnSurfaceVariant
                    else com.google.android.material.R.attr.colorOnSurface
                )
            )
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val STATE_INPUTS = "break_inputs"
        const val STATE_TARGET = "break_target"
        const val STATE_CALCULATED = "break_calculated"
    }
}
