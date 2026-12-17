package io.github.nevamindhaze.melodia.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import io.github.nevamindhaze.melodia.LocalMusic
import io.github.nevamindhaze.melodia.Song
import io.github.nevamindhaze.melodia.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(actions: SongActions) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(granted) {
        if (granted) songs = withContext(Dispatchers.IO) { LocalMusic.load(context) }
    }

    Column(Modifier.fillMaxSize()) {
        Header("Library")
        val all = songs
        when {
            !granted -> Message("Allow access to play the music on this phone.") {
                Button(onClick = { launcher.launch(permission) }) { Text("Allow access") }
            }
            all == null -> Message("Loading…") { CircularProgressIndicator() }
            all.isEmpty() -> Message("No music found on this phone.")
            else -> {
                val shown = remember(all, filter) {
                    if (filter.isBlank()) all
                    else all.filter { it.title.contains(filter, true) || it.artist.contains(filter, true) }
                }
                OutlinedTextField(
                    value = filter, onValueChange = { filter = it }, singleLine = true,
                    placeholder = { Text("Filter ${all.size} songs") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                SongList(shown, actions)
            }
        }
    }
}

@Composable
fun SearchScreen(actions: SongActions) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    fun search() {
        if (query.isBlank()) return
        focus.clearFocus()
        scope.launch {
            loading = true
            error = null
            try {
                results = withContext(Dispatchers.IO) { YouTube.search(query.trim()) }
                if (results.isEmpty()) error = "No songs found."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Search failed: ${e.message ?: e.javaClass.simpleName}"
            }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header("Search")
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Songs on YouTube Music") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        when {
            loading -> Message("Searching…") { CircularProgressIndicator() }
            error != null -> Message(error!!)
            results.isEmpty() -> Message("Find any song, then swipe it right to play next or left to queue it.")
            else -> SongList(results, actions)
        }
    }
}

@Composable
private fun SongList(songs: List<Song>, actions: SongActions) {
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
            SongRow(song, onClick = { actions.play(songs, i) }, actions)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongRow(song: Song, onClick: () -> Unit, actions: SongActions) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        when (it) {
            SwipeToDismissBoxValue.StartToEnd -> actions.playNext(song)
            SwipeToDismissBoxValue.EndToStart -> actions.addToQueue(song)
            SwipeToDismissBoxValue.Settled -> Unit
        }
        false // never dismiss: the row springs back after the action
    })
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = if (right) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (right) Icons.AutoMirrored.Filled.PlaylistPlay else Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = if (right) "Play next" else "Add to queue",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        },
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text(
                    listOfNotNull(song.artist, song.durationMs.takeIf { it > 0 }?.let(::formatMs)).joinToString(" • "),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            },
            leadingContent = { Artwork(song.artUri, Modifier.size(52.dp)) },
        )
    }
}

@Composable
fun Artwork(uri: String?, modifier: Modifier = Modifier) {
    val placeholder = rememberVectorPainter(Icons.Default.MusicNote)
    AsyncImage(
        model = uri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        placeholder = placeholder,
        error = placeholder,
        fallback = placeholder,
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun Header(title: String) {
    Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(16.dp))
}

@Composable
private fun Message(text: String, action: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
            action()
        }
    }
}

fun formatMs(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
