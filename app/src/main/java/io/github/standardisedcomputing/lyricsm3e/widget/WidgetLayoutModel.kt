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
    ): WidgetLayoutModel {
        val previous = state.previousLines.filter { it.isNotBlank() }
        val next = state.nextLines.filter { it.isNotBlank() }
        val stateCurrent = state.currentLine?.takeIf { it.isNotBlank() }

        val currentLine: String?
        val resolvedPrevious: List<String>
        val resolvedNext: List<String>
        if (stateCurrent != null) {
            currentLine = stateCurrent
            resolvedPrevious = previous
            resolvedNext = next
        } else if (next.isNotEmpty()) {
            currentLine = next.first()
            resolvedPrevious = previous
            resolvedNext = next.drop(1)
        } else if (previous.isNotEmpty()) {
            currentLine = previous.last()
            resolvedPrevious = previous.dropLast(1)
            resolvedNext = emptyList()
        } else {
            currentLine = null
            resolvedPrevious = emptyList()
            resolvedNext = emptyList()
        }

        return when (sizeClass) {
            WidgetSizeClass.SMALL -> WidgetLayoutModel(
                sizeClass = sizeClass,
                previousLines = emptyList(),
                currentLine = currentLine,
                nextLines = emptyList(),
                showTrackHeader = false,
                showFullControls = false,
            )

            WidgetSizeClass.MEDIUM -> WidgetLayoutModel(
                sizeClass = sizeClass,
                previousLines = resolvedPrevious.takeLast(1),
                currentLine = currentLine,
                nextLines = resolvedNext.take(1),
                showTrackHeader = true,
                showFullControls = true,
            )

            WidgetSizeClass.LARGE -> WidgetLayoutModel(
                sizeClass = sizeClass,
                previousLines = resolvedPrevious.takeLast(2),
                currentLine = currentLine,
                nextLines = resolvedNext.take(2),
                showTrackHeader = true,
                showFullControls = true,
            )
        }
    }
}
