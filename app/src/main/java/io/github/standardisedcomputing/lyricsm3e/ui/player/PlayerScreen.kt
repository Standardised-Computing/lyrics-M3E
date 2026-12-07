package io.github.standardisedcomputing.lyricsm3e.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.res.painterResource
import io.github.standardisedcomputing.lyricsm3e.R
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine

fun formatPlaybackTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

@Composable
fun PlayerScreen(viewModel: LyricsPlayerViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onPlayerVisible(true)
                Lifecycle.Event.ON_STOP -> viewModel.onPlayerVisible(false)
                Lifecycle.Event.ON_RESUME -> viewModel.refreshNotificationAccess()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            viewModel.onPlayerVisible(false)
        }
    }

    PlayerContent(
        state = state,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSkipNext = viewModel::skipNext,
        onSkipPrevious = viewModel::skipPrevious,
        onSeekTo = viewModel::seekTo,
        onRetryLyrics = viewModel::retryLyrics,
        onOpenNotificationAccessSettings = viewModel::openNotificationAccessSettings,
        onUserScrolled = viewModel::onUserScrolled,
        onReturnToCurrentLyric = viewModel::returnToCurrentLyric,
        modifier = modifier,
    )
}

@Composable
fun PlayerContent(
    state: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onUserScrolled: () -> Unit,
    onReturnToCurrentLyric: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var autoScrolling by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val lyrics = state.lyrics

    LaunchedEffect(state.activeIndex, state.autoFollow) {
        if (state.autoFollow && state.activeIndex >= 0) {
            autoScrolling = true
            try {
                listState.animateScrollToItem(state.activeIndex)
            } finally {
                autoScrolling = false
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !autoScrolling) {
                onUserScrolled()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            state.trackTitle?.let { title ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    state.artist?.takeIf { it.isNotBlank() }?.let { artist ->
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    state.album?.takeIf { it.isNotBlank() }?.let { album ->
                        Text(
                            text = album,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !state.playbackAvailable && !state.notificationAccessGranted -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Notification access needed",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Notification access is used only to read the current " +
                                    "media session. No notifications are read and nothing is uploaded.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = { onOpenNotificationAccessSettings() }) {
                                Text(text = "Grant notification access")
                            }
                        }
                    }

                    !state.playbackAvailable -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "No music playing",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Start playback in Spotify or another player.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    state.isLoadingLyrics && lyrics == null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Finding lyrics…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    state.lyricsUnavailable && lyrics == null -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "No lyrics found for this track",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            state.lyricsError?.let { error ->
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            OutlinedButton(onClick = { onRetryLyrics() }) {
                                Text(text = "Retry")
                            }
                        }
                    }

                    lyrics != null -> {
                        val currentLyrics = lyrics
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 240.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(
                                items = currentLyrics.lines,
                                key = { index, _ -> "${currentLyrics.id}:$index" },
                            ) { index, line ->
                                val isActive = index == state.activeIndex
                                LyricRow(
                                    line = line,
                                    isActiveLine = isActive,
                                    wordIndex = if (isActive) state.wordIndex else -1,
                                    wordProgress = if (isActive) state.wordProgress else 0f,
                                    textSizeSp = state.lyricTextSizeSp,
                                )
                            }
                        }
                    }

                    else -> Box(modifier = Modifier.fillMaxSize())
                }
            }

            val durationMs = state.durationMs
            if (durationMs != null && durationMs > 0L) {
                val sliderDurationMs = durationMs
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    val fraction = (state.positionMs.toFloat() / sliderDurationMs.toFloat())
                        .coerceIn(0f, 1f)
                    Slider(
                        value = scrubbing ?: fraction,
                        onValueChange = { scrubbing = it },
                        onValueChangeFinished = {
                            scrubbing?.let { scrub ->
                                onSeekTo((scrub * sliderDurationMs).toLong())
                            }
                            scrubbing = null
                        },
                        enabled = state.canSeek,
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = formatPlaybackTime(
                                scrubbing?.let { (it * sliderDurationMs).toLong() }
                                    ?: state.positionMs,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = formatPlaybackTime(sliderDurationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onSkipPrevious() },
                    enabled = state.playbackAvailable,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_skip_previous),
                        contentDescription = "Previous track",
                    )
                }
                FilledIconButton(
                    onClick = { onTogglePlayPause() },
                    enabled = state.playbackAvailable,
                ) {
                    if (state.isPlaying) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pause),
                            contentDescription = "Pause",
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                        )
                    }
                }
                IconButton(
                    onClick = { onSkipNext() },
                    enabled = state.playbackAvailable,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_skip_next),
                        contentDescription = "Next track",
                    )
                }
            }
        }

        if (!state.autoFollow && state.activeIndex >= 0) {
            FilledTonalButton(
                onClick = { onReturnToCurrentLyric() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 132.dp),
            ) {
                Text(text = "Return to current lyric")
            }
        }
    }
}

@Composable
fun LyricRow(
    line: LyricLine,
    isActiveLine: Boolean,
    wordIndex: Int,
    wordProgress: Float,
    textSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val annotated = remember(line, isActiveLine, wordIndex, wordProgress, colorScheme) {
        when {
            line.words.isEmpty() -> AnnotatedString(line.text.ifBlank { " " })
            !isActiveLine -> buildAnnotatedString {
                line.words.forEach { word -> append(word.text) }
            }.let { if (it.text.isBlank()) AnnotatedString(" ") else it }

            else -> buildAnnotatedString {
                line.words.forEachIndexed { index, word ->
                    val style = when {
                        index < wordIndex -> SpanStyle(color = colorScheme.primary)
                        index == wordIndex -> SpanStyle(
                            color = colorScheme.primary.copy(
                                alpha = (0.55f + 0.45f * wordProgress).coerceIn(0f, 1f),
                            ),
                            fontWeight = FontWeight.Bold,
                        )

                        else -> SpanStyle(
                            color = colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    }
                    withStyle(style) { append(word.text) }
                }
            }.let { if (it.text.isBlank()) AnnotatedString(" ") else it }
        }
    }

    val textStyle = if (isActiveLine) {
        TextStyle(
            color = colorScheme.onSurface,
            fontSize = (textSizeSp * 1.35f).sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = (textSizeSp * 1.7f).sp,
        )
    } else {
        TextStyle(
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = textSizeSp.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = (textSizeSp * 1.5f).sp,
        )
    }

    Text(
        text = annotated,
        style = textStyle,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    )
}
