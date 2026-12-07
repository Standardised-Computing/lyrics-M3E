package io.github.standardisedcomputing.lyricsm3e.widget

enum class WidgetSizeClass {
    SMALL,
    MEDIUM,
    LARGE,
}

/**
 * What a widget size renders. Glance composables stay thin: they map this
 * model to UI, and the mapping is unit-testable without a launcher.
 */
data class WidgetLayoutModel(
    val sizeClass: WidgetSizeClass,
    val previousLines: List<String>,
    val currentLine: String?,
    val nextLines: List<String>,
    val showTrackHeader: Boolean,
    val showFullControls: Boolean,
)

object WidgetLayoutModelFactory {

    fun sizeClassFor(
        widthDp: Float,
        heightDp: Float,
    ): WidgetSizeClass = when {
        widthDp < 180f || heightDp < 120f -> WidgetSizeClass.SMALL
        widthDp < 300f -> WidgetSizeClass.MEDIUM
        else -> WidgetSizeClass.LARGE
    }

    fun modelFor(
        state: LyricsWidgetState,
        sizeClass: WidgetSizeClass,
    ): WidgetLayoutModel = when (sizeClass) {
        WidgetSizeClass.SMALL -> WidgetLayoutModel(
            sizeClass = sizeClass,
            previousLines = emptyList(),
            currentLine = state.currentLine ?: state.nextLines.firstOrNull(),
            nextLines = emptyList(),
            showTrackHeader = state.trackTitle != null,
            showFullControls = false,
        )

        WidgetSizeClass.MEDIUM -> WidgetLayoutModel(
            sizeClass = sizeClass,
            previousLines = state.previousLines.takeLast(1),
            currentLine = state.currentLine,
            nextLines = state.nextLines.take(1),
            showTrackHeader = true,
            showFullControls = true,
        )

        WidgetSizeClass.LARGE -> WidgetLayoutModel(
            sizeClass = sizeClass,
            previousLines = state.previousLines.takeLast(2),
            currentLine = state.currentLine,
            nextLines = state.nextLines.take(2),
            showTrackHeader = true,
            showFullControls = true,
        )
    }
}
