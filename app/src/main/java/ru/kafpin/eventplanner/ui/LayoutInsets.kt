package ru.kafpin.eventplanner.ui

import android.view.View
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import ru.kafpin.eventplanner.R

internal fun View.applyFormInsets() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { root, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
        root.updatePadding(
            left = bars.left, top = bars.top, right = bars.right, bottom = maxOf(bars.bottom, keyboard.bottom)
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

internal fun LinearLayout.useTwoColumns(first: View, second: View) {
    if (!resources.getBoolean(R.bool.use_two_columns)) return
    orientation = LinearLayout.HORIZONTAL
    val gap = resources.getDimensionPixelSize(R.dimen.column_spacing)
    first.layoutParams = (first.layoutParams as LinearLayout.LayoutParams).apply {
        width = 0
        weight = 1f
    }
    second.layoutParams = (second.layoutParams as LinearLayout.LayoutParams).apply {
        width = 0
        weight = 1f
        marginStart = gap
    }
}
