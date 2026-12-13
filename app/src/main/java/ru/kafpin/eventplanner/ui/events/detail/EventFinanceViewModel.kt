package ru.kafpin.eventplanner.ui.events.detail

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.DisciplineReportDto
import ru.kafpin.eventplanner.data.remote.dto.FinanceSummaryResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest
import java.io.File
import java.io.IOException
import java.nio.file.Files

internal enum class FinanceReportFormat(val mimeType: String, private val suffix: String) {
    EXCEL("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "finance.xlsx"),
    PDF("application/pdf", "checklist.pdf"),
    DISCIPLINE_EXCEL("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "discipline.xlsx"),
    DISCIPLINE_PDF("application/pdf", "discipline.pdf");

    fun fileName(eventId: Long) = "event-$eventId-$suffix"
}

internal data class FinanceReport(val format: FinanceReportFormat, val file: File)

internal data class FinanceState(
    val summary: FinanceSummaryResponseDto? = null,
    val loading: Boolean = false,
    val summaryError: EventRequestException? = null,
    val discipline: DisciplineReportDto? = null,
    val loadingDiscipline: Boolean = false,
    val disciplineError: EventRequestException? = null,
    val report: FinanceReport? = null,
    val exporting: Boolean = false,
    val selectingDestination: Boolean = false,
    val saving: Boolean = false,
    val exportError: EventRequestException? = null,
    @StringRes val notice: Int? = null
) {
    val reportBusy get() = exporting || selectingDestination || saving
}

internal class EventFinanceViewModel(
    private val eventId: Long,
    private val repository: EventDetailRepository,
    private val cacheDir: File,
    private val contentResolver: ContentResolver,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow(FinanceState(
        report = restoreReport(),
        selectingDestination = savedState[SELECTING_DESTINATION_KEY] ?: false
    ))
    val state = mutableState.asStateFlow()

    fun refresh() {
        if (state.value.loading) return
        mutableState.update { it.copy(loading = true, summaryError = null) }
        viewModelScope.launch {
            var offlineNotice: EventRequestException? = null
            val error = eventRequest {
                val snapshot = repository.getFinanceSummary(eventId)
                offlineNotice = snapshot.offlineNotice()
                mutableState.update { it.copy(summary = snapshot.data) }
            }
            mutableState.update {
                it.copy(loading = false, summaryError = error ?: offlineNotice,
                    summary = if (error == null) it.summary else null)
            }
        }
    }

    fun refreshDiscipline() {
        if (state.value.loadingDiscipline) return
        mutableState.update { it.copy(loadingDiscipline = true, disciplineError = null) }
        viewModelScope.launch {
            var offlineNotice: EventRequestException? = null
            val error = eventRequest {
                val snapshot = repository.getDiscipline(eventId)
                offlineNotice = snapshot.offlineNotice()
                mutableState.update { it.copy(discipline = snapshot.data) }
            }
            mutableState.update {
                it.copy(loadingDiscipline = false, disciplineError = error ?: offlineNotice,
                    discipline = if (error == null) it.discipline else null)
            }
        }
    }

    fun download(format: FinanceReportFormat) {
        if (state.value.reportBusy || state.value.summaryError != null) return
        mutableState.update { it.copy(exporting = true, exportError = null, notice = null) }
        viewModelScope.launch {
            val error = eventRequest {
                val response = when (format) {
                    FinanceReportFormat.EXCEL -> repository.downloadExcel(eventId)
                    FinanceReportFormat.PDF -> repository.downloadPdf(eventId)
                    FinanceReportFormat.DISCIPLINE_EXCEL -> repository.downloadDisciplineExcel(eventId)
                    FinanceReportFormat.DISCIPLINE_PDF -> repository.downloadDisciplinePdf(eventId)
                }
                val report = response.use { body ->
                    withContext(Dispatchers.IO) {
                        val root = Files.createDirectories(File(cacheDir, REPORT_DIRECTORY).toPath())
                        val directory = Files.createTempDirectory(root, "export-").toFile()
                        val file = File(directory, format.fileName(eventId))
                        var complete = false
                        try {
                            file.outputStream().use { output ->
                                if (body.byteStream().copyTo(output) == 0L) {
                                    throw EventRequestException(null, R.string.finance_empty_file)
                                }
                            }
                            complete = true
                            FinanceReport(format, file)
                        } finally {
                            if (!complete) {
                                file.delete()
                                directory.delete()
                            }
                        }
                    }
                }
                savedState[REPORT_PATH_KEY] = report.file.path
                savedState[REPORT_FORMAT_KEY] = format.name
                mutableState.update { it.copy(report = report) }
            }
            mutableState.update { it.copy(exporting = false, exportError = error) }
        }
    }

    fun beginSave(): FinanceReport? {
        if (state.value.reportBusy) return null
        val report = availableReport() ?: return null
        savedState[SELECTING_DESTINATION_KEY] = true
        mutableState.update { it.copy(selectingDestination = true) }
        return report
    }

    fun finishSave(destination: Uri?) {
        if (!state.value.selectingDestination) return
        savedState.remove<Boolean>(SELECTING_DESTINATION_KEY)
        mutableState.update { it.copy(selectingDestination = false) }
        if (destination == null) return
        val report = availableReport() ?: return
        mutableState.update { it.copy(saving = true, exportError = null, notice = null) }
        viewModelScope.launch {
            val notice = withContext(Dispatchers.IO) {
                try {
                    report.file.inputStream().use { input ->
                        val output = contentResolver.openOutputStream(destination)
                            ?: throw IOException("Report destination unavailable")
                        output.use { input.copyTo(it) }
                    }
                    R.string.finance_file_saved
                } catch (_: IOException) {
                    R.string.finance_save_error
                } catch (_: SecurityException) {
                    R.string.finance_save_error
                }
            }
            mutableState.update { it.copy(saving = false, notice = notice) }
        }
    }

    fun availableReport(): FinanceReport? {
        val report = state.value.report ?: return null
        if (report.file.isFile) return report
        savedState.remove<String>(REPORT_PATH_KEY)
        savedState.remove<String>(REPORT_FORMAT_KEY)
        mutableState.update { it.copy(report = null, exportError = null, notice = R.string.finance_file_missing) }
        return null
    }

    fun showNotice(@StringRes message: Int) {
        mutableState.update { it.copy(notice = message, exportError = null) }
    }

    private fun restoreReport(): FinanceReport? {
        val path = savedState.get<String>(REPORT_PATH_KEY) ?: return null
        val format = FinanceReportFormat.entries.firstOrNull { it.name == savedState.get<String>(REPORT_FORMAT_KEY) }
            ?: return null
        val file = File(path)
        return if (file.isFile) FinanceReport(format, file) else null
    }

    private companion object {
        const val REPORT_DIRECTORY = "finance_reports"
        const val REPORT_PATH_KEY = "financeReportPath"
        const val REPORT_FORMAT_KEY = "financeReportFormat"
        const val SELECTING_DESTINATION_KEY = "financeSelectingDestination"
    }
}
