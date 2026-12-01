package io.github.alessiosiriano.scontrini.lab

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** One corpus line: what the dictionary says today and what the model proposes. */
data class LineResult(
    val printed: String,
    val store: String?,
    val dictionaryCategory: String?,
    val doubtful: Boolean,
    val suggestion: Suggestion?,
    /** The model's raw answer, shown when it could not be read. */
    val rawAnswer: String,
    val millis: Long,
)

data class LabState(
    /** Name of the model file copied into the app, or null. */
    val modelName: String? = null,
    /** Bytes copied so far while importing a model, or null when not importing. */
    val copiedBytes: Long? = null,
    val running: Boolean = false,
    val loadMillis: Long? = null,
    val linesTotal: Int = 0,
    val results: List<LineResult> = emptyList(),
    /** Highest memory used by the app during the run, in MB. */
    val peakMemoryMb: Int? = null,
    val batteryStart: Int? = null,
    val batteryEnd: Int? = null,
    val single: LineResult? = null,
    /** A failure to show, already in the user's words, or null. */
    val error: String? = null,
)

/**
 * Runs the model on the lines of the real receipts in the test corpus and measures it. Everything heavy runs off the
 * main thread; nothing is written anywhere but this app's own files.
 */
class LabViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application
    private val modelDir = File(app.filesDir, "model")
    private val categories: List<String> = app.resources.getStringArray(R.array.lab_categories).toList()
    private val corpus = Corpus(app.assets, categories)

    private val _state = MutableStateFlow(LabState(modelName = currentModel()?.name))
    val state: StateFlow<LabState> = _state.asStateFlow()

    private var runner: ModelRunner? = null
    private var job: Job? = null

    private fun currentModel(): File? = modelDir.listFiles()?.firstOrNull { it.isFile && it.name != PARTIAL }

    /** Still working, also while a stopped run waits for the model to finish its current line. */
    private val busy: Boolean get() = job?.isCompleted == false

    /** Copies the chosen model file into the app, replacing the previous one. */
    @Suppress("TooGenericExceptionCaught") // A broken model file must show a message, never crash.
    fun importModel(uri: Uri) {
        if (busy) return
        job =
            viewModelScope.launch {
                _state.update { it.copy(copiedBytes = 0, error = null) }
                try {
                    val name = withContext(Dispatchers.IO) { copyModel(uri) }
                    _state.update { LabState(modelName = name) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    withContext(Dispatchers.IO) { modelDir.deleteRecursively() }
                    _state.value = LabState(error = app.getString(R.string.lab_error_copy, e.message))
                }
            }
    }

    fun deleteModel() {
        if (busy) return
        closeRunner()
        modelDir.deleteRecursively()
        _state.value = LabState()
    }

    /** Runs the model on every distinct product line of the corpus ([onlyDoubtful]: only the doubtful ones). */
    @Suppress("TooGenericExceptionCaught") // A broken model file must show a message, never crash.
    fun runCorpus(onlyDoubtful: Boolean) {
        if (busy) return
        job =
            viewModelScope.launch {
                val battery = batteryLevel(app)
                _state.update {
                    it.copy(
                        running = true,
                        results = emptyList(),
                        error = null,
                        batteryStart = battery,
                        batteryEnd = null,
                        peakMemoryMb = null,
                    )
                }
                try {
                    val lines = withContext(Dispatchers.IO) { corpus.lines() }.filter { !onlyDoubtful || it.doubtful }
                    _state.update { it.copy(linesTotal = lines.size) }
                    val model = withContext(Dispatchers.Default) { loadedRunner() }
                    for (line in lines) {
                        val (result, memory) =
                            withContext(Dispatchers.Default) { line.ask(model, categories) to memoryUsedMb() }
                        _state.update {
                            it.copy(results = it.results + result, peakMemoryMb = maxOf(it.peakMemoryMb ?: 0, memory))
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = app.getString(R.string.lab_error_run, e.message)) }
                } finally {
                    _state.update { it.copy(running = false, batteryEnd = batteryLevel(app)) }
                }
            }
    }

    /** Tries one line typed by the user. */
    @Suppress("TooGenericExceptionCaught") // A broken model file must show a message, never crash.
    fun runSingle(text: String) {
        if (busy || text.isBlank()) return
        job =
            viewModelScope.launch {
                _state.update { it.copy(running = true, single = null, error = null) }
                try {
                    val model = withContext(Dispatchers.Default) { loadedRunner() }
                    val result =
                        withContext(Dispatchers.Default) { corpus.lineOf(text.trim(), null).ask(model, categories) }
                    _state.update { it.copy(single = result) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = app.getString(R.string.lab_error_run, e.message)) }
                } finally {
                    _state.update { it.copy(running = false) }
                }
            }
    }

    fun stop() {
        job?.cancel()
    }

    override fun onCleared() {
        // The model may still be answering a line (a stop takes effect after it): close it only when it is done.
        val running = job
        if (running != null && !running.isCompleted) running.invokeOnCompletion { closeRunner() } else closeRunner()
    }

    private fun closeRunner() {
        runner?.close()
        runner = null
    }

    private fun loadedRunner(): ModelRunner {
        runner?.let { return it }
        val file = currentModel() ?: error(app.getString(R.string.lab_no_model))
        val start = SystemClock.elapsedRealtime()
        val loaded = ModelRunner.load(app, file.absolutePath)
        _state.update { it.copy(loadMillis = SystemClock.elapsedRealtime() - start) }
        runner = loaded
        return loaded
    }

    private fun copyModel(uri: Uri): String {
        val name =
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "model.task"
        closeRunner()
        modelDir.deleteRecursively()
        modelDir.mkdirs()
        // Copied under a temporary name and renamed at the end: a copy cut short is never taken for a model.
        val partial = File(modelDir, PARTIAL)
        val input = app.contentResolver.openInputStream(uri) ?: error(app.getString(R.string.lab_no_model))
        input.use { source ->
            partial.outputStream().use { sink ->
                copyWithProgress(source, sink) { total -> _state.update { it.copy(copiedBytes = total) } }
            }
        }
        check(partial.renameTo(File(modelDir, name.replace('/', '_')))) { name }
        return name
    }
}

private const val BUFFER_SIZE = 1 shl 16
private const val PARTIAL = "model.part"

/** Progress is reported every 8 MB copied. */
private const val PROGRESS_STEP = 8L shl 20

private fun copyWithProgress(
    source: InputStream,
    sink: OutputStream,
    onProgress: (Long) -> Unit,
) {
    val buffer = ByteArray(BUFFER_SIZE)
    var total = 0L
    var read = source.read(buffer)
    while (read >= 0) {
        sink.write(buffer, 0, read)
        total += read
        if (total % PROGRESS_STEP < read) onProgress(total)
        read = source.read(buffer)
    }
}
