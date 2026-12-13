package ru.kafpin.eventplanner.ui.events

import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.EventTypeDto
import ru.kafpin.eventplanner.data.remote.dto.TaskCategoryDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateDraftDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateItemDraftDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateResponseDto
import ru.kafpin.eventplanner.data.remote.dto.UnitOfMeasureDto
import ru.kafpin.eventplanner.data.repository.checkStatus
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.data.repository.requireBody
import ru.kafpin.eventplanner.databinding.FragmentTemplatesBinding
import ru.kafpin.eventplanner.ui.applyFormInsets
import ru.kafpin.eventplanner.ui.events.detail.display
import ru.kafpin.eventplanner.ui.events.detail.isPieceUnit
import ru.kafpin.eventplanner.ui.events.detail.taskDecimal
import ru.kafpin.eventplanner.ui.events.detail.useTaskDecimalInput

class TemplatesFragment : Fragment(R.layout.fragment_templates) {
    private enum class Section(val label: Int) {
        CATALOG(R.string.templates_catalog), SAVED(R.string.templates_saved), MINE(R.string.templates_mine)
    }

    private var section = Section.CATALOG
    private var selectedTypeId = 0
    private var editor: AlertDialog? = null
    private var itemEditor: AlertDialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentTemplatesBinding.bind(view)
        val admin = TokenManager(requireContext()).getUserRole() == "ROLE_ADMIN"
        val api = ApiClient.getReferenceApi(requireContext().applicationContext)
        val scope = viewLifecycleOwner.lifecycleScope
        val adapter = TemplateAdapter(::detailsLabel)
        var templates = emptyList<TemplateResponseDto>()
        var types = emptyList<EventTypeDto>()
        var busy = false
        var loadFailed = false
        selectedTypeId = savedInstanceState?.getInt("type") ?: selectedTypeId
        binding.templateTypeFilter.isSaveEnabled = false
        binding.templateSections.isSaveEnabled = false
        section = Section.entries[savedInstanceState?.getInt("section") ?: 0]
        binding.root.applyFormInsets()
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        if (admin) binding.toolbar.setTitle(R.string.templates_system)
        binding.templateSections.isVisible = !admin
        binding.templatesList.layoutManager = LinearLayoutManager(requireContext())
        binding.templatesList.addItemDecoration(DividerItemDecoration(requireContext(), RecyclerView.VERTICAL))
        binding.templatesList.adapter = adapter

        fun render() {
            val query = binding.templateQuery.text.toString().trim()
            val rows = templates.filter {
                (admin || when (section) {
                    Section.CATALOG -> it.isSystem || it.visibility == TemplateVisibility.PUBLIC.name
                    Section.SAVED -> it.saved
                    Section.MINE -> it.owned
                }) && (selectedTypeId == 0 || selectedTypeId == it.typeId) && it.title.contains(query, ignoreCase = true)
            }
            adapter.submitList(rows)
            binding.templatesProgress.isVisible = busy
            binding.templatesRetry.isVisible = loadFailed && !busy
            binding.addTemplate.isVisible = admin || section == Section.MINE
            binding.addTemplate.isEnabled = !busy && types.isNotEmpty()
            binding.templatesMessage.isVisible = !busy && (loadFailed || rows.isEmpty())
            if (!loadFailed) binding.templatesMessage.setText(R.string.templates_empty)
        }

        suspend fun load() {
            val error = eventRequest {
                templates = if (admin) api.getSystemTemplates().requireBody() else api.getTemplates().requireBody()
                val newTypes = api.getEventTypes().requireBody()
                if (newTypes != types) {
                    types = newTypes
                    binding.templateTypeFilter.adapter = choices(listOf(getString(R.string.templates_all_types)) + types.map { it.name })
                    val chosen = types.indexOfFirst { it.typeId == selectedTypeId }
                    if (chosen < 0) selectedTypeId = 0
                    binding.templateTypeFilter.setSelection(chosen + 1)
                }
            }
            loadFailed = error != null
            if (error != null) binding.templatesMessage.text = error.detail ?: getString(error.fallback)
        }

        fun reload() {
            if (busy) return
            busy = true
            render()
            scope.launch {
                load()
                busy = false
                render()
            }
        }

        fun mutate(onSuccess: () -> Unit = {}, operation: suspend () -> Unit) {
            if (busy) return
            busy = true
            render()
            scope.launch {
                val error = eventRequest { operation() }
                if (error == null) {
                    onSuccess()
                    load()
                } else {
                    Snackbar.make(view, error.detail ?: getString(error.fallback), Snackbar.LENGTH_LONG).show()
                }
                busy = false
                render()
            }
        }

        fun openDraft(template: TemplateResponseDto?) {
            if (busy) return
            busy = true
            render()
            scope.launch {
                val error = eventRequest {
                    val categories = api.getTaskCategories().requireBody()
                    val units = api.getUnitsOfMeasure().requireBody()
                    val existingItems = template?.items.orEmpty()
                    if (existingItems.any { row ->
                            categories.none { it.categoryId == row.categoryId } || units.none { it.unitId == row.unitId }
                        } || (template != null && types.none { it.typeId == template.typeId })) {
                        throw EventRequestException(null, R.string.templates_edit_items_unavailable)
                    }
                    val items = existingItems.map {
                        TemplateItemDraftDto(it.title, requireNotNull(it.categoryId), requireNotNull(it.unitId),
                            it.quantity, it.estimatedCost)
                    }
                    showDraft(admin, types, categories, units, template, items) { draft, dialog ->
                        mutate(onSuccess = dialog::dismiss) {
                            when {
                                admin && template != null -> api.updateSystemTemplate(template.templateId, draft).requireBody()
                                admin -> api.createSystemTemplate(draft).requireBody()
                                template != null -> api.updateTemplateDraft(template.templateId, draft).requireBody()
                                else -> api.createTemplateDraft(draft).requireBody()
                            }
                        }
                    }
                }
                if (error != null) Snackbar.make(view, error.detail ?: getString(error.fallback), Snackbar.LENGTH_LONG).show()
                busy = false
                render()
            }
        }

        adapter.open = { template ->
            if (!busy) {
                val items = template.items.orEmpty().joinToString("\n") {
                    getString(R.string.templates_task_summary, it.title, it.quantity.display(), it.unit)
                }.ifEmpty { getString(R.string.templates_no_tasks) }
                val message = listOfNotNull(detailsLabel(template), template.description?.takeIf(String::isNotBlank), items)
                    .joinToString("\n\n")
                val info = MaterialAlertDialogBuilder(requireContext())
                    .setTitle(template.title).setMessage(message).setNegativeButton(R.string.action_cancel_ru, null)
                if (!admin && template.owned && !template.isSystem) {
                    info.setPositiveButton(R.string.template_manage) { _, _ ->
                        val options = templateVisibilityOptions(false)
                        editor = MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.template_manage)
                            .setItems(options.map { getString(it.label) }.toTypedArray()) { _, index ->
                                mutate { api.updateTemplateVisibility(template.templateId, options[index].name).requireBody() }
                            }.setNegativeButton(R.string.action_cancel_ru, null).show()
                    }
                }
                if (!admin && !template.owned) {
                    info.setPositiveButton(if (template.saved) R.string.templates_unbookmark else R.string.templates_bookmark) { _, _ ->
                        mutate {
                            if (template.saved) api.unsaveTemplate(template.templateId).checkStatus()
                            else api.saveTemplate(template.templateId).checkStatus()
                        }
                    }
                }
                if (admin || (template.owned && !template.isSystem)) {
                    info.setNeutralButton(R.string.templates_edit) { _, _ -> openDraft(template) }
                }
                editor = info.show()
            }
        }
        binding.addTemplate.setOnClickListener { openDraft(null) }
        Section.entries.forEach { option ->
            binding.templateSections.addTab(binding.templateSections.newTab().setText(option.label), option == section)
        }
        binding.templateSections.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                section = Section.entries[tab.position]
                render()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        binding.templateTypeFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedTypeId = types.getOrNull(position - 1)?.typeId ?: 0
                render()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = render()
        }
        binding.templateQuery.doAfterTextChanged { render() }
        binding.templatesRetry.setOnClickListener { reload() }
        reload()
    }

    private fun detailsLabel(template: TemplateResponseDto): String {
        val visibility = TemplateVisibility.entries.firstOrNull { it.name == template.visibility }
            ?: if (template.isSystem) TemplateVisibility.SYSTEM else TemplateVisibility.PRIVATE
        return listOfNotNull(template.eventTypeName, getString(visibility.label),
            template.author?.let { getString(R.string.templates_author, it) }).joinToString(" · ")
    }

    private fun showDraft(
        admin: Boolean, types: List<EventTypeDto>, categories: List<TaskCategoryDto>, units: List<UnitOfMeasureDto>,
        template: TemplateResponseDto?, existingItems: List<TemplateItemDraftDto>,
        submit: (TemplateDraftDto, AlertDialog) -> Unit
    ) {
        val form = column()
        val name = form.field(R.string.template_name, 100)
        val description = form.field(R.string.tasks_description, 2000, multiline = true)
        val type = form.select(R.string.create_pick_type, types.map { it.name })
        if (template != null) {
            name.editText?.setText(template.title)
            description.editText?.setText(template.description)
            type.setSelection(types.indexOfFirst { it.typeId == template.typeId })
        }
        val visibilityOptions = templateVisibilityOptions(false)
        val visibility = if (admin || template != null) null else form.select(R.string.template_manage, visibilityOptions.map { getString(it.label) })
        val draftItems = existingItems.toMutableList()
        val rows = column(padded = false)
        form.addView(rows)
        val add = MaterialButton(requireContext()).apply { setText(R.string.templates_add_task) }
        form.addView(add)
        fun renderItems() {
            rows.removeAllViews()
            draftItems.forEachIndexed { index, item ->
                rows.addView(MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = getString(R.string.templates_task_summary, item.title, item.quantity.display(),
                        units.first { it.unitId == item.unitId }.shortName)
                    setOnClickListener {
                        itemEditor = MaterialAlertDialogBuilder(requireContext())
                            .setTitle(item.title)
                            .setItems(arrayOf(getString(R.string.templates_edit_task), getString(R.string.tasks_delete))) { _, action ->
                                if (action == 0) {
                                    showItem(categories, units, item) {
                                        draftItems[index] = it
                                        renderItems()
                                    }
                                } else {
                                    draftItems.removeAt(index)
                                    renderItems()
                                }
                            }
                            .setNegativeButton(R.string.action_cancel_ru, null)
                            .show()
                    }
                })
            }
            add.isEnabled = draftItems.size < 100
        }
        add.setOnClickListener {
            if (categories.isEmpty() || units.isEmpty()) {
                Snackbar.make(requireView(), R.string.tasks_references_missing, Snackbar.LENGTH_LONG).show()
            } else {
                showItem(categories, units) {
                    draftItems.add(it)
                    renderItems()
                }
            }
        }
        renderItems()
        editor = formDialog(if (template == null) R.string.templates_add else R.string.templates_edit, form) { dialog ->
            if (name.value().isBlank()) {
                name.error = getString(R.string.admin_required)
                return@formDialog
            }
            submit(TemplateDraftDto(types[type.selectedItemPosition].typeId, name.value(),
                description.value().ifBlank { null },
                visibility?.let { visibilityOptions[it.selectedItemPosition].name }, draftItems.toList()), dialog)
        }
    }

    private fun showItem(
        categories: List<TaskCategoryDto>, units: List<UnitOfMeasureDto>,
        item: TemplateItemDraftDto? = null, save: (TemplateItemDraftDto) -> Unit
    ) {
        val form = column()
        val title = form.field(R.string.tasks_title, 100)
        val category = form.select(R.string.tasks_category, categories.map { it.name })
        val unit = form.select(R.string.tasks_unit, units.map { it.fullName })
        val quantity = form.field(R.string.tasks_quantity, numeric = true)
        val cost = form.field(R.string.tasks_estimate, numeric = true)
        if (item != null) {
            title.editText?.setText(item.title)
            category.setSelection(categories.indexOfFirst { it.categoryId == item.categoryId })
            unit.setSelection(units.indexOfFirst { it.unitId == item.unitId })
            quantity.editText?.setText(item.quantity.display())
            cost.editText?.setText(item.estimatedCost?.display())
        }
        itemEditor = formDialog(if (item == null) R.string.templates_add_task else R.string.templates_edit_task, form) { dialog ->
            val amount = taskDecimal(quantity.value())
            val expense = taskDecimal(cost.value())
            val selectedUnit = units[unit.selectedItemPosition]
            title.error = if (title.value().isBlank()) getString(R.string.admin_required) else null
            quantity.error = when {
                amount == null || amount.signum() <= 0 -> getString(R.string.tasks_positive)
                selectedUnit.shortName.isPieceUnit() && amount.stripTrailingZeros().scale() > 0 ->
                    getString(R.string.tasks_whole_pieces)
                else -> null
            }
            cost.error = if (cost.value().isNotBlank() && expense == null) getString(R.string.tasks_decimal) else null
            if (amount != null && title.error == null && quantity.error == null && cost.error == null) {
                save(TemplateItemDraftDto(title.value(), categories[category.selectedItemPosition].categoryId,
                    selectedUnit.unitId, amount, expense))
                dialog.dismiss()
            }
        }
    }

    private fun formDialog(title: Int, form: LinearLayout, submit: (AlertDialog) -> Unit): AlertDialog {
        val content = ScrollView(requireContext()).apply { addView(form) }
        val dialog = MaterialAlertDialogBuilder(requireContext()).setTitle(title).setView(content)
            .setNegativeButton(R.string.action_cancel_ru, null).setPositiveButton(android.R.string.ok, null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit(dialog) }
        return dialog
    }

    private fun column(padded: Boolean = true) = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        if (padded) {
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
        }
    }

    private fun LinearLayout.field(label: Int, limit: Int = 0, numeric: Boolean = false, multiline: Boolean = false): TextInputLayout {
        val wrapper = TextInputLayout(context).apply { hint = getString(label) }
        wrapper.addView(TextInputEditText(wrapper.context).apply {
            if (!multiline) setSingleLine()
            if (numeric) useTaskDecimalInput()
            else inputType = InputType.TYPE_CLASS_TEXT or (if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            if (limit > 0) filters = arrayOf(InputFilter.LengthFilter(limit))
        })
        addView(wrapper)
        return wrapper
    }

    private fun LinearLayout.select(label: Int, labels: List<String>): Spinner {
        val selector = Spinner(context).apply {
            id = View.generateViewId()
            adapter = choices(labels)
        }
        addView(TextView(context).apply {
            setText(label)
            labelFor = selector.id
        })
        addView(selector, LinearLayout.LayoutParams(-1, (48 * resources.displayMetrics.density).toInt()))
        return selector
    }

    private fun choices(labels: List<String>) = ArrayAdapter(requireContext(), R.layout.item_event_spinner_label, labels)
    private fun TextInputLayout.value() = editText?.text?.toString()?.trim().orEmpty()

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("section", section.ordinal)
        outState.putInt("type", selectedTypeId)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        itemEditor?.dismiss()
        editor?.dismiss()
        itemEditor = null
        editor = null
        super.onDestroyView()
    }

    private class TemplateAdapter(private val details: (TemplateResponseDto) -> String) :
        ListAdapter<TemplateResponseDto, TemplateAdapter.Holder>(object : DiffUtil.ItemCallback<TemplateResponseDto>() {
            override fun areItemsTheSame(old: TemplateResponseDto, new: TemplateResponseDto) = old.templateId == new.templateId
            override fun areContentsTheSame(old: TemplateResponseDto, new: TemplateResponseDto) = old == new
        }) {
        var open: (TemplateResponseDto) -> Unit = {}

        class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(android.R.id.text1)
            val details: TextView = view.findViewById(android.R.id.text2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val template = getItem(position)
            holder.title.text = template.title
            holder.details.text = details(template)
            holder.itemView.setOnClickListener { open(template) }
        }
    }
}
