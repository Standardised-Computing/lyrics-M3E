package io.github.standardisedcomputing.lyricsm3e.widget

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

object WidgetUpdateScheduler {

    const val DEFAULT_DEBOUNCE_MS = 250L

    /**
     * Meaningful-update policy (plan §7.3/§10.2): snapshot equality removes
     * per-tick noise, debounce coalesces bursts from seeks/track changes.
     * Word boundaries and raw position ticks never reach this flow — the
     * snapshot only changes when the active line, track or play state does.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun meaningfulUpdates(
        states: Flow<LyricsWidgetState>,
        debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    ): Flow<LyricsWidgetState> = states
        .distinctUntilChanged()
        .debounce(debounceMs)
}
