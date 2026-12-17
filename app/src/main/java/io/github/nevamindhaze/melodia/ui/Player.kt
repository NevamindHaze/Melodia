package io.github.nevamindhaze.melodia.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.nevamindhaze.melodia.PlayerViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val item = vm.current ?: return
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }

    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column {
            LinearProgressIndicator(
                progress = { if (vm.duration > 0) vm.position.toFloat() / vm.duration else 0f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
            )
            Row(
                Modifier
                    .offset { IntOffset(offset.value.roundToInt(), 0) }
                    .pointerInput(Unit) {
                        // Swipe left = next, right = previous. Always springs back to the start,
                        // even when there is no previous/next song.
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    when {
                                        offset.value < -threshold -> vm.next()
                                        offset.value > threshold -> vm.previousTrack()
                                    }
                                    offset.animateTo(0f)
                                }
                            },
                            onDragCancel = { scope.launch { offset.animateTo(0f) } },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                scope.launch { offset.snapTo(offset.value + amount) }
                            },
                        )
                    }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(item.mediaMetadata.artworkUri?.toString(), Modifier.size(48.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(item.mediaMetadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        item.mediaMetadata.artist?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { vm.toggle() }) {
                    Icon(
                        if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (vm.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = { vm.next() }, enabled = vm.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                }
            }
        }
    }
}

@Composable
fun FullPlayer(vm: PlayerViewModel, onClose: () -> Unit) {
    val item = vm.current
    LaunchedEffect(item == null) { if (item == null) onClose() }
    if (item == null) return
    var showQueue by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val meta = item.mediaMetadata

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Close player") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showQueue = !showQueue }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, if (showQueue) "Show artwork" else "Show queue")
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 24.dp).fillMaxSize()) {
            if (showQueue) {
                QueueList(vm, Modifier.weight(1f)) { index, removed ->
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar(
                            "Removed ${removed.mediaMetadata.title}", actionLabel = "Undo",
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.restore(index, removed)
                    }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Artwork(meta.artworkUri?.toString(), Modifier.fillMaxWidth().aspectRatio(1f))
                }
            }
            Text(
                meta.title?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 24.dp),
            )
            Text(
                meta.artist?.toString().orEmpty(), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val progress = if (vm.duration > 0) vm.position.toFloat() / vm.duration else 0f
            Slider(
                value = seeking ?: progress,
                onValueChange = { seeking = it },
                onValueChangeFinished = {
                    seeking?.let { vm.seekTo((it * vm.duration).toLong()) }
                    seeking = null
                },
                modifier = Modifier.padding(top = 16.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatMs(seeking?.let { (it * vm.duration).toLong() } ?: vm.position), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(formatMs(vm.duration), style = MaterialTheme.typography.labelMedium)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val active = MaterialTheme.colorScheme.primary
                val idle = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Default.Shuffle, "Shuffle", tint = if (vm.shuffle) active else idle)
                }
                IconButton(onClick = { vm.previous() }) { Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(36.dp)) }
                FilledIconButton(onClick = { vm.toggle() }, modifier = Modifier.size(72.dp)) {
                    Icon(
                        if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (vm.isPlaying) "Pause" else "Play", Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = { vm.next() }, enabled = vm.hasNext) {
                    Icon(Icons.Default.SkipNext, "Next", Modifier.size(36.dp))
                }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(
                        if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        "Repeat", tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) idle else active,
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueList(
    vm: PlayerViewModel,
    modifier: Modifier,
    onRemoved: (Int, androidx.media3.common.MediaItem) -> Unit,
) {
    LazyColumn(modifier.fillMaxWidth()) {
        itemsIndexed(vm.queue) { index, item ->
            val playing = index == vm.currentIndex
            ListItem(
                modifier = Modifier.clickable { vm.jumpTo(index) },
                colors = ListItemDefaults.colors(
                    containerColor = if (playing) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surface,
                ),
                headlineContent = {
                    Text(item.mediaMetadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = {
                    Text(item.mediaMetadata.artist?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingContent = { Artwork(item.mediaMetadata.artworkUri?.toString(), Modifier.size(44.dp)) },
                trailingContent = {
                    IconButton(onClick = { vm.removeAt(index)?.let { onRemoved(index, it) } }) {
                        Icon(Icons.Default.Close, "Remove from queue")
                    }
                },
            )
        }
    }
}
