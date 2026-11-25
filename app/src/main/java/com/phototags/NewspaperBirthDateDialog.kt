package com.phototags

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** Only the animal leaves the calling screen; dates live in this disposable dialog. */
internal object NewspaperBirthDateDialog {
    data class Colors(val surface: Int, val text: Int, val muted: Int, val accent: Int, val border: Int)

    fun create(
        context: Context,
        colors: Colors,
        onBirthDate: (LocalDate) -> Unit,
        onSkip: () -> Unit,
        onDismiss: (AlertDialog) -> Unit,
    ): AlertDialog {
        fun dp(value: Int) = (value * context.resources.displayMetrics.density + 0.5f).toInt()
        fun protect(view: View) {
            view.isSaveEnabled = false
            view.isSaveFromParentEnabled = false
            view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                view.importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
            }
        }
        fun background(fill: Int, border: Int? = null) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(12).toFloat()
            if (border != null) setStroke(dp(1), border)
        }
        val today = LocalDate.now()
        var year: Int? = null
        var month: Int? = null
        var day: Int? = null
        var completed = false
        var monthValues = emptyList<Int>()
        var dayValues = emptyList<Int>()
        val yearValues = NewspaperBirthDateOptions.years(today)
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            protect(this)
        }
        fun text(value: String, size: Float, color: Int) = TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            protect(this)
        }
        panel.addView(text("2027 zodiac reading", 21f, colors.text).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        panel.addView(text("Select your birth date or skip.", 14f, colors.muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(12) })

        fun dropdown(label: String): Spinner {
            val spinner = Spinner(context, Spinner.MODE_DROPDOWN).apply {
                id = View.generateViewId()
                contentDescription = "Birth ${label.lowercase(Locale.ROOT)}"
                backgroundTintList = ColorStateList.valueOf(colors.accent)
                setPopupBackgroundDrawable(background(colors.surface, colors.border))
                protect(this)
            }
            panel.addView(text(label, 12f, colors.muted).apply { labelFor = spinner.id },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            panel.addView(spinner, LinearLayout.LayoutParams(-1, dp(50)))
            return spinner
        }
        val yearPicker = dropdown("Year")
        val monthPicker = dropdown("Month")
        val dayPicker = dropdown("Day")

        fun options(picker: Spinner, label: String, entries: List<String>, selection: Int) {
            picker.adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, listOf(label) + entries) {
                private fun style(view: View, position: Int, popup: Boolean): View = view.apply {
                    (this as TextView).apply {
                        setTextColor(if (position == 0) colors.muted else colors.text)
                        textSize = 16f
                        minHeight = dp(48)
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(8), dp(12), dp(8))
                        if (popup) setBackgroundColor(colors.surface)
                        protect(this)
                    }
                }
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                    style(super.getView(position, convertView, parent), position, false)
                override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                    style(super.getDropDownView(position, convertView, parent), position, true)
            }
            picker.isEnabled = entries.isNotEmpty()
            picker.setSelection(selection, false)
        }
        options(yearPicker, "Select year", yearValues.map(Int::toString), 0)
        options(monthPicker, "Select month", emptyList(), 0)
        options(dayPicker, "Select day", emptyList(), 0)
        panel.addView(text("Your birth date is not saved.", 12f, colors.muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(16) })

        val dialog = AlertDialog.Builder(context).create()
        val continueButton = Button(context).apply {
            text = "Continue"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = background(colors.accent)
            protect(this)
        }
        fun refreshContinue() {
            continueButton.isEnabled = NewspaperBirthDateOptions.date(year, month, day, today) != null
            continueButton.alpha = if (continueButton.isEnabled) 1f else 0.4f
        }
        fun updateDays() {
            dayValues = NewspaperBirthDateOptions.days(year, month, today)
            day = day?.let { value -> dayValues.lastOrNull()?.let { value.coerceAtMost(it) } }
            options(dayPicker, "Select day", dayValues.map(Int::toString), dayValues.indexOf(day) + 1)
            refreshContinue()
        }
        fun listener(onSelection: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!completed && dialog.isShowing && position == parent?.selectedItemPosition) onSelection(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        yearPicker.onItemSelectedListener = listener { position ->
            val selected = yearValues.getOrNull(position - 1)
            if (year != selected) {
                year = selected
                monthValues = NewspaperBirthDateOptions.months(year, today)
                month = month?.let { value -> monthValues.lastOrNull()?.let { value.coerceAtMost(it) } }
                options(monthPicker, "Select month", monthValues.map {
                    Month.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                }, monthValues.indexOf(month) + 1)
                updateDays()
            }
        }
        monthPicker.onItemSelectedListener = listener { position ->
            val selected = monthValues.getOrNull(position - 1)
            if (month != selected) { month = selected; updateDays() }
        }
        dayPicker.onItemSelectedListener = listener { position ->
            day = dayValues.getOrNull(position - 1)
            refreshContinue()
        }
        continueButton.setOnClickListener {
            if (!completed) {
                val selected = NewspaperBirthDateOptions.date(year, month, day, today) ?: return@setOnClickListener
                completed = true
                dialog.dismiss()
                onBirthDate(selected)
            }
        }
        val skip = Button(context).apply {
            text = "Skip"
            isAllCaps = false
            setTextColor(colors.accent)
            background = background(colors.surface, colors.border)
            protect(this)
            setOnClickListener {
                if (!completed) { completed = true; dialog.dismiss(); onSkip() }
            }
        }
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(22), 0, dp(22), dp(18))
            protect(this)
            addView(skip, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(10) })
            addView(continueButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        val scroll = ScrollView(context).apply { protect(this); addView(panel) }
        val content = object : LinearLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val available = (context.resources.displayMetrics.heightPixels - dp(56)).coerceAtLeast(dp(160))
                val limit = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) available
                    else minOf(available, MeasureSpec.getSize(heightMeasureSpec))
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            background = background(colors.surface, colors.border)
            protect(this)
            addView(scroll, LinearLayout.LayoutParams(-1, -2, 1f))
            addView(actions, LinearLayout.LayoutParams(-1, -2))
        }
        dialog.setView(content)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.58f)
                setLayout((context.resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(420)), -2)
            }
        }
        dialog.setOnDismissListener {
            completed = true
            for (picker in listOf(yearPicker, monthPicker, dayPicker)) {
                picker.onItemSelectedListener = null
                picker.adapter = null
            }
            year = null; month = null; day = null
            onDismiss(dialog)
        }
        refreshContinue()
        return dialog
    }
}
