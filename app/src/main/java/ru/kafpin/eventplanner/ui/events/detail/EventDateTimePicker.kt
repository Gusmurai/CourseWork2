package ru.kafpin.eventplanner.ui.events.detail

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import java.time.LocalDateTime

internal fun pickEventDateTime(
    context: Context,
    initial: LocalDateTime,
    futureDatesOnly: Boolean = false,
    show: (Dialog) -> Unit,
    onSelected: (LocalDateTime) -> Unit
) {
    val picker = DatePickerDialog(context, { _, year, month, day ->
        val time = TimePickerDialog(context, { _, hour, minute ->
            onSelected(LocalDateTime.of(year, month + 1, day, hour, minute))
        }, initial.hour, initial.minute, DateFormat.is24HourFormat(context))
        show(time)
    }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
    if (futureDatesOnly) picker.datePicker.minDate = System.currentTimeMillis()
    show(picker)
}
