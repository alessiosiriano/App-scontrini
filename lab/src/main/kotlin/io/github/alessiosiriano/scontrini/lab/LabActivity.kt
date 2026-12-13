package io.github.alessiosiriano.scontrini.lab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class LabActivity : ComponentActivity() {
    private val viewModel: LabViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { LabScreen(viewModel) }
            }
        }
    }
}

@Composable
private fun LabScreen(viewModel: LabViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickModel =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::importModel)
        }
    val pickBackup =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::loadBackup)
        }
    var single by rememberSaveable { mutableStateOf("") }
    val busy = state.running || state.copiedBytes != null || state.readingBackup
    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.lab_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.lab_intro), style = MaterialTheme.typography.bodyMedium)
        }
        item {
            ModelCard(
                state = state,
                busy = busy,
                onPick = { pickModel.launch(arrayOf("*/*")) },
                onDelete = viewModel::deleteModel,
                onGpu = viewModel::setGpu,
            )
        }
        item { BackupCard(state = state, busy = busy, onPick = { pickBackup.launch(arrayOf("*/*")) }) }
        if (state.sortedLines != null) {
            item {
                RunSection(
                    state = state,
                    busy = busy,
                    single = single,
                    onSingleChange = { single = it },
                    viewModel = viewModel,
                )
            }
        }
        state.error?.let { error ->
            item { Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        if (state.results.isNotEmpty() || state.running) {
            item { SummaryCard(state) }
        }
        items(state.results) { ResultRow(it) }
    }
}

@Composable
private fun RunSection(
    state: LabState,
    busy: Boolean,
    single: String,
    onSingleChange: (String) -> Unit,
    viewModel: LabViewModel,
) {
    val ready = !busy && (state.useClassifier || state.modelName != null)
    val sorted = state.sortedLines ?: 0
    val unsorted = state.unsortedLines ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = state.useClassifier, enabled = !busy, onCheckedChange = viewModel::setClassifier)
            Text(stringResource(R.string.lab_use_classifier), style = MaterialTheme.typography.bodyMedium)
        }
        Button(enabled = ready && sorted > 0, onClick = { viewModel.run(RunKind.SORTED) }) {
            Text(stringResource(R.string.lab_run_sorted, sorted))
        }
        OutlinedButton(
            enabled = ready && unsorted > 0,
            onClick = { viewModel.run(RunKind.UNSORTED) },
        ) {
            Text(stringResource(R.string.lab_run_unsorted, unsorted))
        }
        if (state.running) {
            OutlinedButton(onClick = viewModel::stop) { Text(stringResource(R.string.lab_stop)) }
        }
        OutlinedTextField(
            value = single,
            onValueChange = onSingleChange,
            label = { Text(stringResource(R.string.lab_single_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(enabled = ready && single.isNotBlank(), onClick = { viewModel.runSingle(single) }) {
            Text(stringResource(R.string.lab_single_run))
        }
        state.single?.let { ResultRow(it) }
    }
}

@Composable
private fun ModelCard(
    state: LabState,
    busy: Boolean,
    onPick: () -> Unit,
    onDelete: () -> Unit,
    onGpu: (Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = state.modelName?.let { stringResource(R.string.lab_model, it) }
            Text(text = title ?: stringResource(R.string.lab_no_model), style = MaterialTheme.typography.titleSmall)
            state.copiedBytes?.let {
                val copied = stringResource(R.string.lab_copying, it / BYTES_PER_MB)
                Text(copied, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = onPick) { Text(stringResource(R.string.lab_pick_model)) }
                if (state.modelName != null) {
                    OutlinedButton(enabled = !busy, onClick = onDelete) {
                        Text(stringResource(R.string.lab_delete_model))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = state.gpu, enabled = !busy, onCheckedChange = onGpu)
                Text(stringResource(R.string.lab_gpu), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun BackupCard(
    state: LabState,
    busy: Boolean,
    onPick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val sorted = state.sortedLines
            val unsorted = state.unsortedLines
            val text =
                when {
                    state.readingBackup -> stringResource(R.string.lab_backup_reading)
                    sorted != null && unsorted != null -> stringResource(R.string.lab_backup_loaded, sorted, unsorted)
                    else -> stringResource(R.string.lab_no_backup)
                }
            Text(text, style = MaterialTheme.typography.titleSmall)
            Button(enabled = !busy, onClick = onPick) { Text(stringResource(R.string.lab_pick_backup)) }
        }
    }
}

@Composable
private fun SummaryCard(state: LabState) {
    val times = state.results.map { it.millis }
    val score = Score.of(state.results)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.lab_progress, state.results.size, state.linesTotal))
            state.loadMillis?.let { Text(stringResource(R.string.lab_load_time, it)) }
            if (times.isNotEmpty()) {
                Text(stringResource(R.string.lab_times, times.average().toLong(), times.max()))
            }
            Text(
                stringResource(
                    R.string.lab_score_categories,
                    score.categoryRight,
                    score.categoryWrong,
                    score.categoryNoAnswer,
                    score.categoryToJudge,
                ),
            )
            Text(
                stringResource(
                    R.string.lab_score_names,
                    score.nameRight,
                    score.nameWrong,
                    score.nameNoAnswer,
                    score.nameToJudge,
                ),
            )
            Text(stringResource(R.string.lab_score_rejected, score.namesRejected))
            if (!state.constrained) Text(stringResource(R.string.lab_not_constrained))
            state.peakMemoryMb?.let { Text(stringResource(R.string.lab_memory, it)) }
            val start = state.batteryStart
            val end = state.batteryEnd
            if (start != null && end != null) Text(stringResource(R.string.lab_battery, start, end))
        }
    }
}

@Composable
private fun ResultRow(result: TaskResult) {
    val task = result.task
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = task.line.printed, style = MaterialTheme.typography.titleSmall)
        val today = task.todayCategory?.name ?: stringResource(R.string.lab_unassigned)
        Text(stringResource(R.string.lab_today, today), style = MaterialTheme.typography.bodySmall)
        if (task.hasUserAnswer) {
            val yours = listOfNotNull(task.line.ownName, task.ownCategoryName).joinToString(" · ")
            Text(stringResource(R.string.lab_yours, yours), style = MaterialTheme.typography.bodySmall)
        }
        result.categoryVerdict?.let { verdict ->
            val category = result.category?.name ?: stringResource(R.string.lab_dont_know)
            Text(
                stringResource(R.string.lab_model_category, category, verdictText(verdict)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        result.guess?.let {
            Text(stringResource(R.string.lab_guess, it), style = MaterialTheme.typography.bodySmall)
        }
        result.nameVerdict?.let { verdict ->
            val name = result.name ?: stringResource(R.string.lab_dont_know)
            val source = nameSourceText(result)
            Text(
                stringResource(R.string.lab_model_name, name, stringResource(source), verdictText(verdict)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        result.rejectedName?.let {
            Text(stringResource(R.string.lab_name_rejected, it), style = MaterialTheme.typography.bodySmall)
        }
        result.catalogGuess?.let {
            Text(stringResource(R.string.lab_catalog_guess, it), style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.lab_line_time, result.millis), style = MaterialTheme.typography.bodySmall)
    }
}

/** Where the name of [result] comes from. */
private fun nameSourceText(result: TaskResult): Int =
    when {
        result.chosenName != null -> R.string.lab_name_chosen
        result.nameSource == NameSource.CATALOG_SURE -> R.string.lab_name_catalog_sure
        result.nameSource == NameSource.CATALOG -> R.string.lab_name_catalog
        result.nameSource == NameSource.MODEL -> R.string.lab_name_model
        result.nameSource == NameSource.EXPANDER -> R.string.lab_name_expander
        else -> R.string.lab_name_written
    }

@Composable
private fun verdictText(verdict: Verdict): String =
    stringResource(
        when (verdict) {
            Verdict.RIGHT -> R.string.lab_verdict_right
            Verdict.WRONG -> R.string.lab_verdict_wrong
            Verdict.NO_ANSWER -> R.string.lab_verdict_none
            Verdict.TO_JUDGE -> R.string.lab_verdict_judge
        },
    )

private const val BYTES_PER_MB = 1L shl 20
