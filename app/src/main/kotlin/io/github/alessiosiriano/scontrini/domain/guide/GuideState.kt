package io.github.alessiosiriano.scontrini.domain.guide

/** Whether the guide was already shown (scelta F1): it opens by itself only the first time the app is started. */
interface GuideState {
    val seen: Boolean

    /** Called when the guide is finished or skipped. */
    fun markSeen()
}
