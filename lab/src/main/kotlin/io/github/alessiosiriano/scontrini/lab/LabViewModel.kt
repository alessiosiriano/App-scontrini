package io.github.alessiosiriano.scontrini.lab

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductCatalog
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

/** Which lines a run asks about. */
enum class RunKind {
    /** Lines the user sorted: the model's answers are checked against the user's. */
    SORTED,

    /** Lines still "Da assegnare" or with an abbreviated name: the user judges. */
    UNSORTED,
}

data class LabState(
    /** Name of the model file copied into the app, or null. */
    val modelName: String? = null,
    /** Bytes copied so far while importing a model, or null when not importing. */
    val copiedBytes: Long? = null,
    val gpu: Boolean = true,
    /** Run the small category classifier shipped with the app instead of the language model file. */
    val useClassifier: Boolean = true,
    /** Read from the user's backup: lines the model can be checked on, and lines still unsorted. */
    val sortedLines: Int? = null,
    val unsortedLines: Int? = null,
    val readingBackup: Boolean = false,
    val running: Boolean = false,
    val loadMillis: Long? = null,
    val linesTotal: Int = 0,
    val results: List<TaskResult> = emptyList(),
    /** False when the engine could not bind the answers to the allowed format. */
    val constrained: Boolean = true,
    /** Highest memory used by the app during the run, in MB. */
    val peakMemoryMb: Int? = null,
    val batteryStart: Int? = null,
    val batteryEnd: Int? = null,
    val single: TaskResult? = null,
    /** A failure to show, already in the user's words, or null. */
    val error: String? = null,
)

/**
 * Runs the model on the lines of the user's own receipts, read from a backup file, and measures it. Everything heavy
 * runs off the main thread; nothing is written anywhere but this app's own files, and the receipts data stays in
 * memory only.
 */
@Suppress("TooManyFunctions") // One screen's actions: model, backup, runs; splitting them would hide the flow.
class LabViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application
    private val modelDir = File(app.filesDir, "model")
    private val backupReader = BackupReader(File(app.cacheDir, "backup.db")).apply { clear() }

    private val _state = MutableStateFlow(LabState(modelName = currentModel()?.name))
    val state: StateFlow<LabState> = _state.asStateFlow()

    private var runner: ModelRunner? = null
    private var data: UserData? = null
    private var tasks: List<LineTask> = emptyList()
    private var job: Job? = null

    private fun currentModel(): File? = modelDir.listFiles()?.firstOrNull { it.isFile && it.name != PARTIAL }

    /** Still working, also while a stopped run waits for the model to finish its current line. */
    private val busy: Boolean get() = job?.isCompleted == false

    /** Copies the chosen model file into the app, replacing the previous one. */
    fun importModel(uri: Uri) =
        launchGuarded(R.string.lab_error_copy, onFailure = { modelDir.deleteRecursively() }) {
            _state.update { it.copy(copiedBytes = 0, error = null) }
            try {
                val name = withContext(Dispatchers.IO) { copyModel(uri) }
                _state.update { it.copy(modelName = name, results = emptyList(), loadMillis = null) }
            } finally {
                // After a failed copy the old model is gone too: the screen must not offer it any more.
                _state.update { it.copy(copiedBytes = null, modelName = currentModel()?.name, single = null) }
            }
        }

    fun deleteModel() {
        if (busy) return
        closeRunner()
        modelDir.deleteRecursively()
        _state.update { it.copy(modelName = null, results = emptyList(), loadMillis = null, single = null) }
    }

    /** Reads categories, corrections and lines from a backup file of the receipts app. */
    fun loadBackup(uri: Uri) =
        launchGuarded(R.string.lab_error_backup) {
            _state.update { it.copy(readingBackup = true, error = null) }
            try {
                val (read, planned) =
                    withContext(Dispatchers.Default) {
                        val input = app.contentResolver.openInputStream(uri) ?: error(uri.toString())
                        val read = input.use(backupReader::read)
                        read to Planner.plan(read)
                    }
                data = read
                tasks = planned
                _state.update {
                    it.copy(
                        sortedLines = planned.count { task -> task.hasUserAnswer },
                        unsortedLines = planned.count { task -> !task.hasUserAnswer },
                        results = emptyList(),
                        single = null,
                    )
                }
            } finally {
                _state.update { it.copy(readingBackup = false) }
            }
        }

    fun setGpu(gpu: Boolean) {
        if (busy) return
        closeRunner()
        _state.update { it.copy(gpu = gpu, loadMillis = null) }
    }

    fun setClassifier(use: Boolean) {
        if (busy) return
        // The language model leaves memory: a classifier run measures only itself.
        closeRunner()
        _state.update { it.copy(useClassifier = use, results = emptyList(), loadMillis = null, single = null) }
    }

    /** Asks the model, or the trained classifier and word expander, about every line of [kind]. */
    fun run(kind: RunKind) {
        val userData = data ?: return
        val classifier = _state.value.useClassifier
        val chosen = tasks.filter { it.hasUserAnswer == (kind == RunKind.SORTED) }
        launchGuarded(R.string.lab_error_run) {
            _state.update {
                it.copy(
                    running = true,
                    results = emptyList(),
                    error = null,
                    linesTotal = chosen.size,
                    batteryStart = batteryLevel(app),
                    batteryEnd = null,
                    peakMemoryMb = null,
                    constrained = true,
                )
            }
            try {
                val answer = withContext(Dispatchers.Default) { answerer(classifier) }
                for (task in chosen) {
                    val (result, memory) =
                        withContext(Dispatchers.Default) {
                            answer(task, userData) to memoryUsedMb()
                        }
                    _state.update {
                        it.copy(
                            results = it.results + result,
                            peakMemoryMb = maxOf(it.peakMemoryMb ?: 0, memory),
                            constrained = runner?.constrained ?: true,
                        )
                    }
                }
            } finally {
                _state.update { it.copy(running = false, batteryEnd = batteryLevel(app)) }
            }
        }
    }

    /** Tries one line typed by the user, as if it were new. */
    fun runSingle(text: String) {
        val userData = data ?: return
        if (text.isBlank()) return
        launchGuarded(R.string.lab_error_run) {
            _state.update { it.copy(running = true, single = null, error = null) }
            try {
                val result =
                    withContext(Dispatchers.Default) {
                        val line = RealLine(text.trim(), null, null, null)
                        val task =
                            Planner.plan(userData.copy(lines = listOf(line))).firstOrNull()
                                ?: forcedTask(line)
                        answerer(_state.value.useClassifier)(task, userData)
                    }
                _state.update { it.copy(single = result, constrained = runner?.constrained ?: it.constrained) }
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

    /** A typed line the app already knows is still asked about, so that the user sees what the model says. */
    private fun forcedTask(line: RealLine) =
        LineTask(
            line = line,
            todayCategory = null,
            todayName = null,
            ownCategoryName = null,
            askCategory = true,
            askName = true,
            nameCandidates = emptyList(),
            categoryExamples = emptyList(),
            nameExamples = emptyList(),
        )

    @Suppress("TooGenericExceptionCaught") // A broken file or model must show a message, never crash.
    private fun launchGuarded(
        errorText: Int,
        onFailure: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        if (busy) return
        job =
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    withContext(Dispatchers.IO) { onFailure() }
                    _state.update { it.copy(error = app.getString(errorText, e.message ?: e.javaClass.simpleName)) }
                }
            }
    }

    /** The language model or the classifier, loaded and ready to answer one line at a time. */
    private fun answerer(classifier: Boolean): (LineTask, UserData) -> TaskResult {
        if (!classifier) {
            val model = loadedRunner()
            return { task, userData -> task.ask(model, userData, SystemClock::elapsedRealtime) }
        }
        val start = SystemClock.elapsedRealtime()
        val model = CategoryModel.shipped ?: error(app.getString(R.string.lab_no_classifier))
        val expander = NameExpander.shipped ?: error(app.getString(R.string.lab_no_classifier))
        // Only the model trained for names (tools/colab names its file "modello-nomi") writes names here: a general
        // model, asked with the line alone, would be slow and mostly thrown away.
        val names = currentModel()?.takeIf { NAME_MODEL in it.name.lowercase() }?.let { loadedRunner() }
        val catalog = ProductCatalog.shipped
        _state.update { it.copy(loadMillis = SystemClock.elapsedRealtime() - start) }
        val models = TrainedModels(model, expander, names, catalog)
        return { task, userData -> task.classify(models, userData, SystemClock::elapsedRealtime) }
    }

    private fun closeRunner() {
        runner?.close()
        runner = null
    }

    private fun loadedRunner(): ModelRunner {
        runner?.let { return it }
        val file = currentModel() ?: error(app.getString(R.string.lab_no_model))
        val start = SystemClock.elapsedRealtime()
        val loaded = ModelRunner.load(file.absolutePath, app.cacheDir.absolutePath, _state.value.gpu)
        _state.update { it.copy(loadMillis = SystemClock.elapsedRealtime() - start) }
        runner = loaded
        return loaded
    }

    private fun copyModel(uri: Uri): String {
        val name =
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "model.litertlm"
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
private const val NAME_MODEL = "nomi"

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
