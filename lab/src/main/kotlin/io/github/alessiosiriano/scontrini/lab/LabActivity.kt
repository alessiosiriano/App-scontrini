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
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    var single by rememberSaveable { mutableStateOf("") }
    val busy = state.running || state.copiedBytes != null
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
            )
        }
        if (state.modelName != null) {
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
        if (state.results.isNotEmpty() || state.linesTotal > 0) {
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = { viewModel.runCorpus(onlyDoubtful = true) }) {
                Text(stringResource(R.string.lab_run_doubtful))
            }
            OutlinedButton(enabled = !busy, onClick = { viewModel.runCorpus(onlyDoubtful = false) }) {
                Text(stringResource(R.string.lab_run_all))
            }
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
        OutlinedButton(enabled = !busy && single.isNotBlank(), onClick = { viewModel.runSingle(single) }) {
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
        }
    }
}

@Composable
private fun SummaryCard(state: LabState) {
    val times = state.results.map { it.millis }
    val understood = state.results.count { it.suggestion != null }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.lab_progress, state.results.size, state.linesTotal))
            state.loadMillis?.let { Text(stringResource(R.string.lab_load_time, it)) }
            if (times.isNotEmpty()) {
                Text(stringResource(R.string.lab_times, times.average().toLong(), times.max()))
                Text(stringResource(R.string.lab_understood, understood, state.results.size))
            }
            state.peakMemoryMb?.let { Text(stringResource(R.string.lab_memory, it)) }
            val start = state.batteryStart
            val end = state.batteryEnd
            if (start != null && end != null) Text(stringResource(R.string.lab_battery, start, end))
        }
    }
}

@Composable
private fun ResultRow(result: LineResult) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = result.printed, style = MaterialTheme.typography.titleSmall)
        val today = result.dictionaryCategory ?: stringResource(R.string.lab_unassigned)
        Text(stringResource(R.string.lab_today, today), style = MaterialTheme.typography.bodySmall)
        val suggestion = result.suggestion
        val model =
            if (suggestion == null) {
                stringResource(R.string.lab_unreadable, result.rawAnswer.take(RAW_PREVIEW).trim())
            } else {
                stringResource(
                    R.string.lab_answer,
                    suggestion.name ?: stringResource(R.string.lab_no_name),
                    suggestion.category ?: stringResource(R.string.lab_unassigned),
                )
            }
        Text(model, style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.lab_line_time, result.millis), style = MaterialTheme.typography.bodySmall)
    }
}

private const val BYTES_PER_MB = 1L shl 20
private const val RAW_PREVIEW = 120
