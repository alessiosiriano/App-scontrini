package io.github.alessiosiriano.scontrini.lab

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.Closeable

/**
 * The language model loaded from a `.litertlm` file on the phone (LiteRT-LM engine). Every call blocks: run it off
 * the main thread. The engine applies the model's own conversation format, so the question reaches the model as a
 * user message and the answer ends where the model ends its turn.
 */
class ModelRunner private constructor(
    private val engine: Engine,
) : Closeable,
    Answerer {
    /**
     * False once the engine refused to bind the answer to the question's pattern: from then on the model writes
     * freely and the answer is read as well as possible (shown in the lab's summary).
     */
    @Volatile
    var constrained: Boolean = true
        private set

    /**
     * One answer, in a fresh conversation so that earlier lines do not influence it. The native engine reports an
     * unsupported answer format with various errors: then the model writes freely, as the lab's summary says.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    override fun answer(question: Question): String {
        if (!constrained) return send(question, constrainedFormat = false)
        return try {
            send(question, constrainedFormat = true)
        } catch (e: RuntimeException) {
            // Only when the same question works without the format was the format the problem; otherwise the
            // second failure reaches the screen as it is.
            send(question, constrainedFormat = false).also { constrained = false }
        }
    }

    private fun send(
        question: Question,
        constrainedFormat: Boolean,
    ): String {
        val config =
            ConversationConfig(
                samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
                maxOutputToken = question.maxAnswerTokens,
                enableResponseFormat = constrainedFormat,
            )
        return engine.createConversation(config).use { conversation ->
            val format = if (constrainedFormat) ResponseFormat.regex(question.answerPattern) else null
            conversation.sendMessage(question.text, responseFormat = format).toString()
        }
    }

    override fun close() = engine.close()

    companion object {
        private const val MAX_TOKENS = 1024

        /** Loads the model; [gpu] uses the phone's graphics processor, faster but not available on every phone. */
        fun load(
            modelPath: String,
            cacheDir: String,
            gpu: Boolean,
        ): ModelRunner {
            val engine =
                Engine(
                    EngineConfig(
                        modelPath = modelPath,
                        backend = if (gpu) Backend.GPU() else Backend.CPU(),
                        maxNumTokens = MAX_TOKENS,
                        cacheDir = cacheDir,
                    ),
                )
            engine.initialize()
            return ModelRunner(engine)
        }
    }
}
