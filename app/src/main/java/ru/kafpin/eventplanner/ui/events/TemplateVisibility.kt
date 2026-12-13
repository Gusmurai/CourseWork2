package ru.kafpin.eventplanner.ui.events

import ru.kafpin.eventplanner.R

internal enum class TemplateVisibility(val label: Int) {
    PRIVATE(R.string.template_private),
    PUBLIC(R.string.template_public),
    SYSTEM(R.string.template_system)
}

internal fun templateVisibilityOptions(admin: Boolean) =
    TemplateVisibility.entries.filter { admin || it != TemplateVisibility.SYSTEM }
