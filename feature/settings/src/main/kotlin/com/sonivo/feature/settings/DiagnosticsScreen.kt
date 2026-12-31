package com.sonivo.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** One source on the page. Holds nothing that must stay secret: no address, key or search word. */
data class SourceCheck(val id: String, val name: String, val enabled: Boolean, val configured: Boolean, /** Why it can't be used, in the words of the source. */ val missing: String, val report: ProviderReport, val approved: Boolean, val licensing: String)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(private val catalog: CatalogRepository, private val videos: VideoRepository, registry: ProviderRegistry, reports: SourceReports, connectivity: Connectivity) : ViewModel() {
    val online = connectivity.online
    val checks = combine(catalog.sources, videos.access, reports.all) { sources, access, all ->
        sources.map { s -> SourceCheck(s.info.id, s.info.name, s.enabled, s.health != ProviderHealth.BLOCKED, if (s.health == ProviderHealth.BLOCKED) s.detail else "", s.report, s.info.isSample || s.info.id in registry.approved, s.info.licensing) } +
            if (access == VideoAccess.MISSING) emptyList() else listOf(SourceCheck(YOUTUBE, "YouTube", access == VideoAccess.ON, access != VideoAccess.NO_KEY, "", all[YOUTUBE] ?: ProviderReport(), YOUTUBE in registry.approved, ""))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val running = MutableStateFlow(false)
    /** Asks every source that is switched on. */
    fun check() { if (running.value) return; viewModelScope.launch { running.value = true; catalog.refresh(); if (videos.access.first() == VideoAccess.ON) videos.section(HomeSectionType.POPULAR, refresh = true); running.value = false } }
    private companion object { const val YOUTUBE = "youtube" }
}

@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel = hiltViewModel()) {
    val checks by vm.checks.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    DiagnosticsContent(checks, running, online, vm::check)
}

@Composable
fun DiagnosticsContent(checks: List<SourceCheck>, running: Boolean, online: Boolean, onCheck: () -> Unit) = Page(stringResource(R.string.source_diagnostics)) {
    val c = Sonivo.colors
    SText(stringResource(if (online) R.string.diagnostics_intro else R.string.youre_offline), Modifier.padding(bottom = Space.md), color = c.textSecondary)
    Pill(stringResource(if (running) R.string.checking else R.string.check_all_sources), onCheck, Modifier.fillMaxWidth().padding(bottom = Space.sm), enabled = !running && online)
    checks.forEach { s ->
        Column(Modifier.fillMaxWidth().padding(vertical = Space.s12).semantics(mergeDescendants = true) { }) {
            SText(s.name, style = Type.titleMd)
            val r = s.report
            Fact(R.string.diag_state, stringResource(if (s.enabled) R.string.on else R.string.off))
            Fact(R.string.diag_configuration, if (s.configured) stringResource(R.string.diag_complete) else s.missing.ifEmpty { stringResource(R.string.videos_need_a_key) }, !s.configured)
            val failed = r.lastErrorAt > r.lastSuccessAt
            Fact(R.string.diag_answer, if (r.lastAnswerAt == 0L) stringResource(R.string.diag_not_asked) else if (failed) stringResource(R.string.diag_failed) else stringResource(R.string.diag_ok), failed)
            Fact(R.string.diag_success, time(r.lastSuccessAt))
            Fact(R.string.diag_error, if (r.lastErrorAt == 0L) stringResource(R.string.none) else r.lastError + ", " + time(r.lastErrorAt), failed)
            Fact(R.string.diag_results, "${r.titles}")
            Fact(R.string.diag_permission, stringResource(if (s.approved) R.string.diag_approved else R.string.diag_not_approved) + if (s.licensing.isEmpty()) "" else ". " + s.licensing)
        }
        Hairline()
    }
}

@Composable
private fun time(at: Long) = if (at == 0L) stringResource(R.string.never) else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))

@Composable
private fun Fact(label: Int, value: String, bad: Boolean = false) = Row(Modifier.padding(top = Space.xs), Arrangement.spacedBy(Space.s12)) {
    SText(stringResource(label), Modifier.weight(.38f), Type.label, Sonivo.colors.textSecondary)
    SText(value, Modifier.weight(.62f), Type.label, if (bad) Sonivo.colors.error else Sonivo.colors.textPrimary, FontWeight.Medium)
}
