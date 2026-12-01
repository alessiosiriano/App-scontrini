package io.github.alessiosiriano.scontrini.lab

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.Closeable

/** The language model loaded from a file on the phone. Every call blocks: run it off the main thread. */
class ModelRunner private constructor(
    private val inference: LlmInference,
) : Closeable {
    /** One answer for one prompt, in a fresh session so that earlier lines do not influence it. */
    fun answer(prompt: String): String {
        val options =
            LlmInferenceSession.LlmInferenceSessionOptions
                .builder()
                .setTopK(1)
                .setTemperature(0f)
                .build()
        val session = LlmInferenceSession.createFromOptions(inference, options)
        try {
            session.addQueryChunk(prompt)
            return session.generateResponse()
        } finally {
            session.close()
        }
    }

    override fun close() = inference.close()

    companion object {
        private const val MAX_TOKENS = 768

        fun load(
            context: Context,
            modelPath: String,
        ): ModelRunner {
            val options =
                LlmInference.LlmInferenceOptions
                    .builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(MAX_TOKENS)
                    .build()
            return ModelRunner(LlmInference.createFromOptions(context, options))
        }
    }
}
