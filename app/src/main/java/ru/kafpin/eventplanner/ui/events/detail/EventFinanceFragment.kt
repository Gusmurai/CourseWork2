package ru.kafpin.eventplanner.ui.events.detail

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.DisciplineReportDto
import ru.kafpin.eventplanner.data.remote.dto.FinanceSummaryResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.databinding.FragmentEventFinanceBinding
import ru.kafpin.eventplanner.ui.useTwoColumns
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

class EventFinanceFragment : Fragment(R.layout.fragment_event_finance) {

    private val money = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).apply {
        currency = Currency.getInstance("RUB")
    }

    private val viewModel: EventFinanceViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                EventFinanceViewModel(
                    requireArguments().getLong(ARG_EVENT_ID),
                    EventDetailRepository.create(context),
                    context.cacheDir,
                    context.contentResolver,
                    createSavedStateHandle()
                )
            }
        }
    }

    private val chooseDestination = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.finishSave(if (it.resultCode == Activity.RESULT_OK) it.data?.data else null)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventFinanceBinding.bind(view)
        binding.financeSections.useTwoColumns(binding.balanceSection, binding.transferSection)
        binding.financeRefresh.setOnClickListener { viewModel.refresh() }
        binding.btnDownloadExcel.setOnClickListener { viewModel.download(FinanceReportFormat.EXCEL) }
        binding.btnDownloadPdf.setOnClickListener { viewModel.download(FinanceReportFormat.PDF) }
        binding.showDiscipline.setOnClickListener { viewModel.refreshDiscipline() }
        binding.downloadDisciplineExcel.setOnClickListener { viewModel.download(FinanceReportFormat.DISCIPLINE_EXCEL) }
        binding.downloadDisciplinePdf.setOnClickListener { viewModel.download(FinanceReportFormat.DISCIPLINE_PDF) }
        binding.saveReport.setOnClickListener { saveReport() }
        binding.openReport.setOnClickListener { openReport(share = false) }
        binding.shareReport.setOnClickListener { openReport(share = true) }

        var displayedSummary: FinanceSummaryResponseDto? = null
        var displayedDiscipline: DisciplineReportDto? = null
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    binding.financeProgress.isVisible = state.loading
                    binding.financeRefresh.isEnabled = !state.loading
                    binding.financeRefresh.setText(if (state.summaryError != null) R.string.events_retry else R.string.finance_refresh)
                    binding.financeError.isVisible = state.summaryError != null
                    binding.financeError.text = state.summaryError?.let(::describe)
                    binding.financeContent.isVisible = state.summary != null
                    if (state.summary != null && state.summary != displayedSummary) {
                        displayedSummary = state.summary
                        renderSummary(binding, state.summary)
                    }
                    binding.showDiscipline.isEnabled = !state.loadingDiscipline
                    binding.showDiscipline.setText(when {
                        state.disciplineError != null -> R.string.events_retry
                        state.discipline != null -> R.string.finance_refresh
                        else -> R.string.discipline_show
                    })
                    val disciplineStatus = if (state.loadingDiscipline) getString(R.string.discipline_loading)
                        else state.disciplineError?.let(::describe)
                    binding.disciplineStatus.isVisible = disciplineStatus != null
                    binding.disciplineStatus.text = disciplineStatus
                    if (state.discipline != null && displayedDiscipline != state.discipline) {
                        displayedDiscipline = state.discipline
                        renderDiscipline(binding.disciplineGuests, state.discipline)
                    }
                    renderReport(binding, state)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun renderSummary(binding: FragmentEventFinanceBinding, summary: FinanceSummaryResponseDto) {
        binding.totalPlanned.text = getString(R.string.finance_planned, formatAmount(summary.totalPlanned))
        binding.totalSpent.text = getString(R.string.finance_actual, formatAmount(summary.totalSpent))
        binding.averageShare.text = getString(R.string.finance_average_share, formatAmount(summary.sharePerPerson))
        binding.memberCount.text = getString(R.string.finance_members, summary.acceptedMemberCount)

        binding.financeBalances.removeAllViews()
        if (summary.balances.isEmpty()) {
            addText(binding.financeBalances, getString(R.string.finance_no_balances))
        }
        summary.balances.forEach { member ->
            addText(binding.financeBalances, member.fullName, heading = true)
            addText(binding.financeBalances, getString(R.string.finance_paid_share,
                formatAmount(member.totalPaid), formatAmount(member.share ?: summary.sharePerPerson)))
            val balance = when (member.balance.signum()) {
                -1 -> getString(R.string.finance_owes, formatAmount(member.balance.abs()))
                1 -> getString(R.string.finance_to_receive, formatAmount(member.balance))
                else -> getString(R.string.finance_settled)
            }
            addText(binding.financeBalances, balance)
        }

        binding.financeTransfers.removeAllViews()
        val transfers = summary.transfers
        when {
            transfers == null -> addText(binding.financeTransfers, getString(R.string.finance_transfers_unavailable))
            transfers.isEmpty() -> addText(binding.financeTransfers, getString(R.string.finance_no_transfers))
            else -> transfers.forEach { transfer ->
                addText(binding.financeTransfers, getString(R.string.finance_transfer,
                    transfer.fromName, transfer.toName, formatAmount(transfer.amount)), heading = true)
            }
        }
    }

    private fun renderDiscipline(parent: LinearLayout, report: DisciplineReportDto) {
        parent.removeAllViews()
        addText(parent, getString(R.string.discipline_method))
        if (report.guests.isEmpty()) addText(parent, getString(R.string.discipline_no_guests))
        val percent = java.text.NumberFormat.getPercentInstance(java.util.Locale.forLanguageTag("ru")).apply {
            maximumFractionDigits = 1
        }
        report.guests.forEach { guest ->
            addText(parent, guest.fullName, heading = true)
            addText(parent, getString(R.string.discipline_guest, guest.taken, guest.completedOnTime, guest.cancelled))
            val rating = guest.reliabilityIndex?.let { percent.format(it / 100) } ?: getString(R.string.discipline_no_rating)
            addText(parent, getString(R.string.discipline_rating, rating))
        }
    }

    private fun addText(parent: LinearLayout, value: String, heading: Boolean = false) {
        val context = parent.context
        val top = if (heading) (8 * context.resources.displayMetrics.density).toInt() else 0
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = top }
        parent.addView(MaterialTextView(context).apply {
            text = value
            setTextAppearance(
                if (heading) com.google.android.material.R.style.TextAppearance_Material3_TitleSmall
                else com.google.android.material.R.style.TextAppearance_Material3_BodyMedium
            )
        }, params)
    }

    private fun renderReport(binding: FragmentEventFinanceBinding, state: FinanceState) {
        binding.btnDownloadExcel.isEnabled = !state.reportBusy && state.summaryError == null
        binding.btnDownloadPdf.isEnabled = !state.reportBusy && state.summaryError == null
        binding.downloadDisciplinePdf.isEnabled = !state.reportBusy && state.summaryError == null
        binding.downloadDisciplineExcel.isEnabled = !state.reportBusy && state.summaryError == null
        binding.reportActions.isVisible = state.report != null
        binding.reportFileName.text = state.report?.file?.name
        binding.saveReport.isEnabled = !state.reportBusy
        binding.openReport.isEnabled = !state.reportBusy
        binding.shareReport.isEnabled = !state.reportBusy

        val status = when {
            state.exporting -> getString(R.string.finance_downloading)
            state.saving -> getString(R.string.finance_saving)
            state.exportError != null -> getString(R.string.finance_download_error, describe(state.exportError))
            else -> state.notice?.let { getString(it) }
        }
        binding.reportStatus.text = status
        binding.reportStatus.isVisible = status != null
    }

    private fun saveReport() {
        val report = viewModel.beginSave() ?: return
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = report.format.mimeType
            putExtra(Intent.EXTRA_TITLE, report.file.name)
        }
        try {
            chooseDestination.launch(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.finishSave(null)
            viewModel.showNotice(R.string.finance_save_unavailable)
        }
    }

    private fun openReport(share: Boolean) {
        val report = viewModel.availableReport() ?: return
        val context = requireContext()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.finance-reports", report.file)
        val intent = (if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = report.format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
            }
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, report.format.mimeType)
        }).apply {
            clipData = ClipData.newRawUri(report.file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(if (share) Intent.createChooser(intent, getString(R.string.finance_share)) else intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showNotice(if (share) R.string.finance_share_unavailable else R.string.finance_viewer_unavailable)
        }
    }

    private fun formatAmount(amount: BigDecimal?) =
        amount?.let { money.format(it) } ?: getString(R.string.finance_amount_unavailable)

    private fun describe(error: EventRequestException) = error.detail ?: getString(error.fallback)

    companion object {
        private const val ARG_EVENT_ID = "arg_event_id"

        fun newInstance(eventId: Long) = EventFinanceFragment().apply {
            arguments = Bundle().apply { putLong(ARG_EVENT_ID, eventId) }
        }
    }
}
