package com.azlan.soundmark

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Progress for one song's offline download. */
private sealed interface SongDownloadState {
    data object Queued : SongDownloadState
    data class Downloading(val fraction: Float) : SongDownloadState
    data class Failed(val message: String) : SongDownloadState
}

class MainActivity : ComponentActivity() {

    private var pendingShare by mutableStateOf<String?>(null)
    private var updateInfo by mutableStateOf<UpdateInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingShare = intent.getStringExtra(Intent.EXTRA_TEXT)
        setContent {
            SoundmarkTheme {
                val share = pendingShare
                if (share != null) {
                    ShareScreen(sharedText = share, onDone = { pendingShare = null })
                } else {
                    MainScreen(
                        updateInfo = updateInfo,
                        onDismissUpdate = { updateInfo = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (pendingShare == null && UpdateChecker.shouldCheck()) {
            lifecycleScope.launch {
                val info = UpdateChecker.check(BuildConfig.VERSION_NAME)
                if (info != null && pendingShare == null) {
                    updateInfo = info
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShare = intent.getStringExtra(Intent.EXTRA_TEXT)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    updateInfo: UpdateInfo? = null,
    onDismissUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { SongStore(context) }
    var playlists by remember { mutableStateOf(store.loadPlaylists()) }
    var songs by remember { mutableStateOf(store.load()) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var playerSaveMatch by remember { mutableStateOf<YouTubeMatch?>(null) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    // In-app playback state. One ExoPlayer instance is reused for every song.
    var playingSong by remember { mutableStateOf<Song?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var playerLoading by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf("") }
    var playerMatch by remember { mutableStateOf<YouTubeMatch?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var retryKey by remember { mutableStateOf(0) }
    // True while the current audio comes from a downloaded file, so playback
    // errors can say "download is broken" instead of "link expired".
    var playingLocal by remember { mutableStateOf(false) }

    // Offline downloads run one at a time so playlist downloads stay gentle on
    // the public stream instances.
    val downloadQueue = remember { mutableStateListOf<String>() }
    var downloadStates by remember { mutableStateOf<Map<String, SongDownloadState>>(emptyMap()) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val player = remember {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
            )
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)

        // DefaultDataSource sends file:// URIs (downloaded songs) to a local
        // file reader and only uses the HTTP factory for streaming. Passing the
        // HTTP factory directly made downloaded songs fail to play.
        val mediaDataSourceFactory =
            DefaultDataSource.Factory(context, httpDataSourceFactory)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(mediaDataSourceFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    true
                )
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                durationMs = player.duration.takeIf { it > 0 } ?: durationMs
                if (playbackState == Player.STATE_READY) playerLoading = false
            }

            override fun onPlayerError(error: PlaybackException) {
                playerLoading = false
                playerError = if (playingLocal) {
                    "Couldn't play the downloaded file. Remove it and download again."
                } else {
                    "Playback failed. The link may have expired — tap Retry."
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Resolve a fresh YouTube stream whenever a different song is chosen.
    LaunchedEffect(playingSong, retryKey) {
        val song = playingSong ?: return@LaunchedEffect
        playerLoading = true
        playerError = ""
        playerMatch = null
        positionMs = 0L
        durationMs = 0L
        player.stop()

        // A downloaded copy always wins, so playback also works offline and is
        // never affected by an expired stream link.
        val localFile = DownloadStore.localFile(context, song)
        if (localFile != null) {
            playingLocal = true
            playerMatch = if (song.youtubeTitle.isNotBlank()) {
                YouTubeMatch(song.youtubeId, song.youtubeTitle, song.youtubeAuthor)
            } else {
                null
            }
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(localFile)))
            player.prepare()
            player.play()
            return@LaunchedEffect
        }

        // The song thinks it is downloaded but the file is gone (cleared
        // storage or a cancelled download). Clear the stale badge.
        if (song.downloadFile.isNotBlank()) {
            store.updateDownloadFile(song.id, "")
            songs = store.load()
        }
        playingLocal = false

        val result = withContext(Dispatchers.IO) {
            runCatching { YouTube.resolveStream(song) }.getOrNull()
        }

        if (playingSong?.id != song.id) return@LaunchedEffect

        if (result == null) {
            playerLoading = false
            playerError = "Couldn't find a playable YouTube copy. Check your internet and try again."
            return@LaunchedEffect
        }

        playerMatch = YouTubeMatch(result.videoId, result.title, result.author)
        if (song.youtubeId != result.videoId || song.youtubeTitle != result.title) {
            store.updateYouTubeMatch(song.id, result.videoId, result.title, result.author)
            songs = store.load()
        }

        player.setMediaItem(MediaItem.fromUri(result.url))
        player.prepare()
        player.play()
    }

    LaunchedEffect(playingSong, isPlaying) {
        while (playingSong != null) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0 } ?: durationMs
            delay(500)
        }
    }

    val closePlayer = {
        player.stop()
        player.clearMediaItems()
        playingSong = null
        showPlayer = false
        playerLoading = false
        playerError = ""
        playerMatch = null
        isPlaying = false
        playingLocal = false
        positionMs = 0L
        durationMs = 0L
    }

    val togglePlayback = {
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }
            isPlaying -> player.pause()
            else -> player.play()
        }
    }

    val playSong: (Song) -> Unit = { song ->
        when {
            playingSong?.id != song.id -> {
                playingSong = song
                showPlayer = true
            }
            playerError.isNotBlank() -> retryKey++
            else -> togglePlayback()
        }
    }

    // Adds songs to the single download worker. Already downloaded or active
    // songs are ignored so a playlist download can be tapped repeatedly.
    val enqueueDownloads: (List<Song>) -> Unit = { requested ->
        val toQueue = requested
            .distinctBy { it.id }
            .filterNot { DownloadStore.exists(context, it) }
            .filterNot { song ->
                downloadQueue.contains(song.id) ||
                    downloadStates[song.id] is SongDownloadState.Downloading
            }

        when {
            requested.isEmpty() -> Unit
            toQueue.isEmpty() -> {
                Toast.makeText(
                    context,
                    "Those songs are already downloaded or queued",
                    Toast.LENGTH_SHORT
                ).show()
            }
            else -> {
                toQueue.forEach { song ->
                    downloadQueue.add(song.id)
                    downloadStates = downloadStates + (song.id to SongDownloadState.Queued)
                }
                val count = toQueue.size
                Toast.makeText(
                    context,
                    "Downloading $count song${if (count == 1) "" else "s"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val songId = downloadQueue.firstOrNull()
            if (songId == null) {
                delay(500)
                continue
            }
            downloadQueue.removeAt(0)

            val song = store.load().firstOrNull { it.id == songId }
            if (song == null) {
                downloadStates = downloadStates - songId
                continue
            }
            if (DownloadStore.exists(context, song)) {
                downloadStates = downloadStates - songId
                continue
            }

            downloadStates = downloadStates + (songId to SongDownloadState.Downloading(0f))

            try {
                val downloaded = withContext(Dispatchers.IO) {
                    val stream = YouTube.resolveStream(song)
                        ?: throw IllegalStateException("No playable YouTube copy found")
                    val fileName = DownloadStore.download(
                        context = context,
                        songId = songId,
                        url = stream.url
                    ) { written, total ->
                        // -1 means the server did not send a size, so the UI
                        // shows an indeterminate spinner instead of a percent.
                        val fraction = if (total > 0) {
                            (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            -1f
                        }
                        mainHandler.post {
                            if (downloadStates[songId] is SongDownloadState.Downloading) {
                                downloadStates = downloadStates + (
                                    songId to SongDownloadState.Downloading(fraction)
                                    )
                            }
                        }
                    }
                    fileName to stream
                }

                // The song may have been deleted while it was downloading.
                if (store.load().none { it.id == songId }) {
                    DownloadStore.delete(context, downloaded.first)
                    downloadStates = downloadStates - songId
                    continue
                }

                val (fileName, stream) = downloaded
                store.updateYouTubeMatch(songId, stream.videoId, stream.title, stream.author)
                store.updateDownloadFile(songId, fileName)
                songs = store.load()
                downloadStates = downloadStates - songId
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                downloadStates = downloadStates + (songId to SongDownloadState.Failed(message))
                Toast.makeText(
                    context,
                    "Download failed: ${song.title.ifBlank { "song" }}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Clean up artwork and abandoned downloads left behind if the app closed.
    LaunchedEffect(Unit) {
        val storedSongs = store.load()
        ThumbnailStore.prune(
            context,
            storedSongs.map { it.thumbnailFile }.filter { it.isNotBlank() }.toSet()
        )
        DownloadStore.prune(
            context,
            storedSongs.map { it.downloadFile }.filter { it.isNotBlank() }.toSet()
        )
    }

    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
    val visibleSongs = selectedPlaylist?.let { playlist ->
        songs.filter { playlist.id in it.playlistIds }
    } ?: songs
    val visibleDownloadedCount = visibleSongs.count { it.downloadFile.isNotBlank() }
    val visibleDownloading = visibleSongs.any { song ->
        downloadStates[song.id] is SongDownloadState.Downloading ||
            downloadStates[song.id] is SongDownloadState.Queued
    }
    val allVisibleDownloaded = visibleSongs.isNotEmpty() &&
        visibleDownloadedCount == visibleSongs.size

    Scaffold(
        topBar = {
            if (selectedPlaylist != null) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                selectedPlaylist.name,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${visibleSongs.size} song${if (visibleSongs.size == 1) "" else "s"}" +
                                    "  ·  $visibleDownloadedCount downloaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedPlaylistId = null }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (visibleSongs.isNotEmpty()) {
                            IconButton(
                                onClick = { enqueueDownloads(visibleSongs) },
                                enabled = !allVisibleDownloaded
                            ) {
                                if (visibleDownloading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        if (allVisibleDownloaded) {
                                            Icons.Default.Check
                                        } else {
                                            Icons.Default.Download
                                        },
                                        contentDescription = if (allVisibleDownloaded) {
                                            "Playlist downloaded"
                                        } else {
                                            "Download playlist"
                                        }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text("Soundmark", fontWeight = FontWeight.SemiBold)
                            Text(
                                "${songs.size} song${if (songs.size == 1) "" else "s"}  ·  " +
                                    "${playlists.size} playlist${if (playlists.size == 1) "" else "s"}  ·  v1.15",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearch = true }) {
                            Icon(Icons.Default.Search, contentDescription = "Search music")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add song manually")
            }
        },
        bottomBar = {
            playingSong?.let { song ->
                MiniPlayerBar(
                    song = song,
                    isPlaying = isPlaying,
                    loading = playerLoading,
                    onToggle = {
                        if (playerError.isNotBlank()) retryKey++
                        else togglePlayback()
                    },
                    onOpen = { showPlayer = true },
                    onClose = closePlayer
                )
            }
        }
    ) { padding ->
        if (selectedPlaylist != null) {
            if (visibleSongs.isEmpty()) {
                EmptyPlaylistState(padding)
            } else {
                SongList(
                    songs = visibleSongs,
                    padding = padding,
                    downloadStates = downloadStates,
                    onPlay = playSong,
                    onCopy = { song ->
                        copyToClipboard(context, song.displayName)
                        Toast.makeText(context, "Copied: ${song.displayName}", Toast.LENGTH_SHORT).show()
                    },
                    onSearch = { song -> searchInSimpMusic(context, song) },
                    onDelete = { song ->
                        val wasOnlyHere = song.playlistIds.size <= 1
                        store.removeFromPlaylist(song.id, selectedPlaylist.id)
                        songs = store.load()
                        if (playingSong?.id == song.id) closePlayer()
                        Toast.makeText(
                            context,
                            if (wasOnlyHere) "Song deleted" else "Removed from ${selectedPlaylist.name}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }
        } else {
            PlaylistList(
                playlists = playlists,
                songs = songs,
                padding = padding,
                downloadStates = downloadStates,
                onCreate = { showNewPlaylistDialog = true },
                onOpen = { playlist -> selectedPlaylistId = playlist.id },
                onDownloadAll = { playlistSongs -> enqueueDownloads(playlistSongs) },
                onDelete = { playlist -> playlistToDelete = playlist }
            )
        }
    }

    if (showAddDialog) {
        val initialPlaylistId = selectedPlaylistId
            ?: playlists.firstOrNull()?.id
            ?: DEFAULT_PLAYLIST_ID

        AddSongDialog(
            playlists = playlists,
            songs = songs,
            initialPlaylistId = initialPlaylistId,
            onDismiss = { showAddDialog = false },
            onSave = { title, artist, playlistIds ->
                store.add(
                    Song(
                        title = title,
                        artist = artist,
                        link = "",
                        date = nowString(),
                        playlistIds = playlistIds
                    )
                )
                songs = store.load()
                showAddDialog = false
                Toast.makeText(context, "Song saved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showSettings) {
        SettingsDialog(
            currentKey = store.apiKey,
            onDismiss = { showSettings = false },
            onSave = { key ->
                store.apiKey = key
                Toast.makeText(context, "API key saved on this device", Toast.LENGTH_SHORT).show()
                showSettings = false
            }
        )
    }

    if (showNewPlaylistDialog) {
        NewPlaylistDialog(
            onDismiss = { showNewPlaylistDialog = false },
            onSave = { name ->
                val trimmed = name.trim()
                when {
                    trimmed.isBlank() -> {
                        Toast.makeText(context, "Enter a playlist name", Toast.LENGTH_SHORT).show()
                    }
                    playlists.any { it.name.equals(trimmed, true) } -> {
                        Toast.makeText(context, "That playlist already exists", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        store.createPlaylist(trimmed)
                        playlists = store.loadPlaylists()
                        showNewPlaylistDialog = false
                        Toast.makeText(context, "Playlist created", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    playlistToDelete?.let { playlist ->
        val fallbackName = playlists.firstOrNull { it.id == DEFAULT_PLAYLIST_ID }?.name
            ?: DEFAULT_PLAYLIST_NAME
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            title = { Text("Delete playlist?") },
            text = { Text("Songs in \"${playlist.name}\" will move to \"$fallbackName\".") },
            confirmButton = {
                TextButton(onClick = {
                    store.deletePlaylist(playlist.id)
                    playlists = store.loadPlaylists()
                    songs = store.load()
                    playlistToDelete = null
                    Toast.makeText(context, "Playlist deleted", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPlayer) {
        playingSong?.let { playing ->
            // Keep the dialog in sync when a download finishes while it is open.
            val song = songs.firstOrNull { it.id == playing.id } ?: playing
            PlayerDialog(
                song = song,
                match = playerMatch,
                isPlaying = isPlaying,
                loading = playerLoading,
                error = playerError,
                positionMs = positionMs,
                durationMs = durationMs,
                isDownloaded = DownloadStore.exists(context, song),
                downloadState = downloadStates[song.id],
                canDownload = songs.any { it.id == song.id },
                onToggle = {
                    if (playerError.isNotBlank()) {
                        playerError = ""
                        retryKey++
                    } else {
                        togglePlayback()
                    }
                },
                onSeek = { ms ->
                    player.seekTo(ms)
                    positionMs = ms
                },
                onRetry = {
                    playerError = ""
                    retryKey++
                },
                onDownload = { enqueueDownloads(listOf(song)) },
                onDeleteDownload = {
                    DownloadStore.delete(context, song.downloadFile)
                    store.updateDownloadFile(song.id, "")
                    songs = store.load()
                    downloadStates = downloadStates - song.id
                    Toast.makeText(context, "Download removed", Toast.LENGTH_SHORT).show()
                },
                onSaveToPlaylist = {
                    playerSaveMatch = YouTubeMatch(
                        videoId = song.youtubeId,
                        title = song.title,
                        author = song.artist
                    )
                },
                onSearch = { searchInSimpMusic(context, song) },
                onClose = { showPlayer = false }
            )
        }
    }

    if (showSearch) {
        SearchDialog(
            playlists = playlists,
            songs = songs,
            playingVideoId = playingSong?.youtubeId.orEmpty(),
            onPlay = { match ->
                val current = playingSong
                if (current?.youtubeId == match.videoId) {
                    // Same song again: resume rather than restart.
                    if (playerError.isNotBlank()) {
                        retryKey++
                    } else if (!isPlaying) {
                        player.play()
                    }
                } else {
                    playingSong = songFromMatch(match)
                }
                showSearch = false
            },
            onSaved = {
                songs = store.load()
                playlists = store.loadPlaylists()
            },
            onClose = { showSearch = false }
        )
    }

    playerSaveMatch?.let { match ->
        SaveMatchDialog(
            match = match,
            playlists = playlists,
            songs = songs,
            onDismiss = { playerSaveMatch = null },
            onSaved = {
                playerSaveMatch = null
                songs = store.load()
                playlists = store.loadPlaylists()
            }
        )
    }

    updateInfo?.let { info ->
        UpdateAvailableDialog(
            info = info,
            currentVersion = BuildConfig.VERSION_NAME,
            onDownload = {
                UpdateChecker.download(context, info.downloadUrl)
                onDismissUpdate()
            },
            onDismiss = onDismissUpdate
        )
    }
}

@Composable
private fun UpdateAvailableDialog(
    info: UpdateInfo,
    currentVersion: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val changelog = formatChangelog(info.changelog)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update available") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Soundmark v${info.version} is ready to install.",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "You have v$currentVersion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (changelog.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        changelog,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) {
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later")
            }
        }
    )
}

/** Turns the release notes Markdown into something readable in a plain Text. */
private fun formatChangelog(body: String): String {
    val lines = body.trim().lines().toMutableList()

    // The release body often starts with "Soundmark vX.Y.Z", which the
    // dialog title already covers.
    if (lines.firstOrNull()?.trim()?.startsWith("Soundmark v", ignoreCase = true) == true) {
        lines.removeAt(0)
        if (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
    }

    return lines.joinToString("\n") { line ->
        line.replace("**", "")
            .replace("__", "")
            .replace(Regex("^\\s*[-*]\\s+"), "• ")
    }
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}

@Composable
private fun PlaylistList(
    playlists: List<Playlist>,
    songs: List<Song>,
    padding: PaddingValues,
    downloadStates: Map<String, SongDownloadState>,
    onCreate: () -> Unit,
    onOpen: (Playlist) -> Unit,
    onDownloadAll: (List<Song>) -> Unit,
    onDelete: (Playlist) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Playlists",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onCreate) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("New playlist")
                }
            }
        }

        items(playlists, key = { it.id }) { playlist ->
            val playlistSongs = songs.filter { playlist.id in it.playlistIds }
            val downloadedCount = playlistSongs.count { it.downloadFile.isNotBlank() }
            val downloading = playlistSongs.any { song ->
                downloadStates[song.id] is SongDownloadState.Downloading ||
                    downloadStates[song.id] is SongDownloadState.Queued
            }
            val deleteAction: (() -> Unit)? = if (playlist.id != DEFAULT_PLAYLIST_ID) {
                { onDelete(playlist) }
            } else {
                null
            }
            PlaylistCard(
                playlist = playlist,
                songCount = playlistSongs.size,
                downloadedCount = downloadedCount,
                downloading = downloading,
                onDownload = { onDownloadAll(playlistSongs) },
                onOpen = { onOpen(playlist) },
                onDelete = deleteAction
            )
        }

        if (songs.isEmpty()) {
            item {
                Text(
                    "Share an Instagram audio page to Soundmark, or tap + to add a song manually.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    songCount: Int,
    downloadedCount: Int,
    downloading: Boolean,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "$songCount song${if (songCount == 1) "" else "s"}" +
                        "  ·  $downloadedCount downloaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (songCount > 0) {
                IconButton(
                    onClick = onDownload,
                    enabled = downloadedCount < songCount
                ) {
                    if (downloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            if (downloadedCount == songCount) {
                                Icons.Default.Check
                            } else {
                                Icons.Default.Download
                            },
                            contentDescription = if (downloadedCount == songCount) {
                                "Playlist downloaded"
                            } else {
                                "Download playlist"
                            }
                        )
                    }
                }
            }
            onDelete?.let { delete ->
                IconButton(onClick = delete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete playlist",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPlaylistState(padding: PaddingValues) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "This playlist is empty",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Share a song to Soundmark or tap + to add one here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SongList(
    songs: List<Song>,
    padding: PaddingValues,
    downloadStates: Map<String, SongDownloadState>,
    onPlay: (Song) -> Unit,
    onCopy: (Song) -> Unit,
    onSearch: (Song) -> Unit,
    onDelete: (Song) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            SongCard(
                song = song,
                playlistCount = song.playlistIds.size,
                downloadState = downloadStates[song.id],
                onPlay = { onPlay(song) },
                onCopy = { onCopy(song) },
                onSearch = { onSearch(song) },
                onDelete = { onDelete(song) }
            )
        }
    }
}

@Composable
private fun SongCard(
    song: Song,
    playlistCount: Int = 1,
    downloadState: SongDownloadState? = null,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onSearch: () -> Unit,
    onDelete: () -> Unit
) {
    val downloadNote = when (val state = downloadState) {
        SongDownloadState.Queued -> "Queued"
        is SongDownloadState.Downloading ->
            if (state.fraction >= 0f) {
                "Downloading ${(state.fraction * 100).toInt()}%"
            } else {
                "Downloading…"
            }
        is SongDownloadState.Failed -> "Download failed"
        null -> if (song.downloadFile.isNotBlank()) "Downloaded" else ""
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onPlay() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            SongThumbnail(fileName = song.thumbnailFile, size = 112.dp, remoteUrl = song.thumbnailUrl)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (song.artist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(song.date)
                        if (playlistCount > 1) append("  ·  in $playlistCount playlists")
                        if (downloadNote.isNotBlank()) append("  ·  $downloadNote")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onPlay) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy name")
                    }
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Default.Search, contentDescription = "Search in SimpMusic")
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

/** Shows saved artwork, or a music note placeholder while there is none. */
@Composable
private fun SongThumbnail(
    fileName: String,
    size: Dp,
    remoteUrl: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = fileName) {
        value = if (fileName.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { ThumbnailStore.load(context, fileName) }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        val artwork = bitmap
        if (artwork != null) {
            Image(
                bitmap = artwork.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (remoteUrl.isNotBlank()) {
            AsyncImage(
                model = remoteUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

@Composable
private fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    loading: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongThumbnail(fileName = song.thumbnailFile, size = 48.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song.artist.ifBlank { "Tap to open player" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
            } else {
                IconButton(onClick = onToggle) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Stop playback")
            }
        }
    }
}

@Composable
private fun PlayerDialog(
    song: Song,
    match: YouTubeMatch?,
    isPlaying: Boolean,
    loading: Boolean,
    error: String,
    positionMs: Long,
    durationMs: Long,
    isDownloaded: Boolean,
    downloadState: SongDownloadState?,
    canDownload: Boolean,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
    onDeleteDownload: () -> Unit,
    onSaveToPlaylist: () -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Now playing",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close player")
                    }
                }

                Spacer(Modifier.weight(1f))

                SongThumbnail(
                    fileName = song.thumbnailFile,
                    size = 260.dp,
                    remoteUrl = song.thumbnailUrl
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    song.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (song.artist.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                match?.let {
                    Spacer(Modifier.height(8.dp))
                    val credit = buildString {
                        append("YouTube · ")
                        append(it.title)
                        if (it.author.isNotBlank()) {
                            append(" · ")
                            append(it.author)
                        }
                    }
                    Text(
                        credit,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(20.dp))

                when {
                    error.isNotBlank() -> {
                        Text(
                            error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onRetry) { Text("Retry") }
                            TextButton(onClick = onSearch) { Text("Search in SimpMusic") }
                        }
                    }

                    loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(36.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Finding this song on YouTube…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    else -> {
                        var seeking by remember { mutableStateOf<Float?>(null) }
                        val duration = durationMs.coerceAtLeast(1L)
                        val sliderValue = (seeking ?: positionMs.toFloat())
                            .coerceIn(0f, duration.toFloat())

                        Slider(
                            value = sliderValue,
                            onValueChange = { seeking = it },
                            onValueChangeFinished = {
                                seeking?.let { onSeek(it.toLong()) }
                                seeking = null
                            },
                            valueRange = 0f..duration.toFloat(),
                            enabled = durationMs > 0
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                formatTime(seeking?.toLong() ?: positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                formatTime(durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        IconButton(onClick = onToggle, modifier = Modifier.size(72.dp)) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                when {
                    !canDownload -> {
                        OutlinedButton(onClick = onSaveToPlaylist) {
                            Icon(
                                Icons.Default.PlaylistAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Save to playlist")
                        }
                    }

                    downloadState is SongDownloadState.Downloading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (downloadState.fraction >= 0f) {
                                    "Downloading ${(downloadState.fraction * 100).toInt()}%"
                                } else {
                                    "Downloading…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    downloadState is SongDownloadState.Queued -> {
                        Text(
                            "Queued for download",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    downloadState is SongDownloadState.Failed -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Download failed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            TextButton(onClick = onDownload) { Text("Retry download") }
                        }
                    }

                    isDownloaded -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Downloaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = onDeleteDownload) { Text("Remove") }
                        }
                    }

                    else -> {
                        OutlinedButton(onClick = onDownload) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Download for offline")
                        }
                    }
                }

                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Turns a search result into a playable, not-yet-saved song. */
private fun songFromMatch(match: YouTubeMatch): Song = Song(
    id = "yt-${match.videoId}",
    title = match.title,
    artist = match.author,
    link = YouTube.watchUrl(match.videoId),
    date = "",
    playlistIds = emptyList(),
    youtubeId = match.videoId,
    youtubeTitle = match.title,
    youtubeAuthor = match.author,
    thumbnailUrl = YouTube.thumbnailUrl(match.videoId)
)

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, secs)
    }
}

@Composable
private fun SearchDialog(
    playlists: List<Playlist>,
    songs: List<Song>,
    playingVideoId: String,
    onPlay: (YouTubeMatch) -> Unit,
    onSaved: () -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<YouTubeMatch>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var searchRequest by remember { mutableStateOf(0) }
    var savingMatch by remember { mutableStateOf<YouTubeMatch?>(null) }

    LaunchedEffect(searchRequest) {
        if (searchRequest == 0) return@LaunchedEffect
        val term = query.trim()
        if (term.isBlank()) return@LaunchedEffect

        searching = true
        error = ""
        hasSearched = true
        val found = withContext(Dispatchers.IO) {
            runCatching { YouTube.search(term) }.getOrNull()
        }
        searching = false

        if (found == null) {
            results = emptyList()
            error = "Couldn't reach the music search. Check your internet and try again."
        } else {
            results = found
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Search",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close search")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Songs, artists, albums…") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            IconButton(onClick = {
                                query = ""
                                results = emptyList()
                                hasSearched = false
                                error = ""
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { if (query.isNotBlank() && !searching) searchRequest++ }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { if (query.isNotBlank() && !searching) searchRequest++ },
                    enabled = query.isNotBlank() && !searching,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Search YouTube")
                }

                Spacer(Modifier.height(12.dp))

                when {
                    searching -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    error.isNotBlank() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }

                    results.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (hasSearched) {
                                    "No songs found. Try a different name."
                                } else {
                                    "Search for any song and play it right away. " +
                                        "Save it to a playlist if you like it."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results, key = { it.videoId }) { match ->
                                SearchResultRow(
                                    match = match,
                                    isPlaying = match.videoId == playingVideoId,
                                    onPlay = { onPlay(match) },
                                    onSave = { savingMatch = match }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    savingMatch?.let { match ->
        SaveMatchDialog(
            match = match,
            playlists = playlists,
            songs = songs,
            onDismiss = { savingMatch = null },
            onSaved = {
                savingMatch = null
                onSaved()
            }
        )
    }
}

@Composable
private fun SaveMatchDialog(
    match: YouTubeMatch,
    playlists: List<Playlist>,
    songs: List<Song>,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SongStore(context) }
    val alreadyIn = songs
        .filter {
            it.youtubeId == match.videoId || it.matchesEntry(match.title, match.author)
        }
        .flatMap { it.playlistIds }
        .toSet()
    val selectableIds = playlists.map { it.id }.filterNot { it in alreadyIn }
    var selectedIds by remember(match.videoId) {
        mutableStateOf(selectableIds.take(1).toSet())
    }
    val targetIds = selectedIds.filterNot { it in alreadyIn }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save to playlist") },
        text = {
            Column {
                Text(
                    match.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (match.author.isNotBlank()) {
                    Text(
                        match.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(12.dp))
                PlaylistMultiSelect(
                    playlists = playlists,
                    selectedIds = selectedIds,
                    alreadyIn = alreadyIn,
                    onToggle = { id ->
                        selectedIds = if (id in selectedIds) {
                            selectedIds - id
                        } else {
                            selectedIds + id
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = targetIds.isNotEmpty(),
                onClick = {
                    val names = playlists
                        .filter { it.id in targetIds }
                        .joinToString(", ") { it.name }
                    store.add(
                        Song(
                            title = match.title,
                            artist = match.author,
                            link = YouTube.watchUrl(match.videoId),
                            date = nowString(),
                            playlistIds = targetIds,
                            youtubeId = match.videoId,
                            youtubeTitle = match.title,
                            youtubeAuthor = match.author,
                            thumbnailUrl = YouTube.thumbnailUrl(match.videoId)
                        )
                    )
                    onSaved()
                    Toast.makeText(context, "Saved to $names", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SearchResultRow(
    match: YouTubeMatch,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onPlay() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = YouTube.thumbnailUrl(match.videoId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    match.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isPlaying) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(match.author.ifBlank { "YouTube" })
                        val duration = formatDuration(match.durationSeconds)
                        if (duration.isNotBlank()) {
                            append("  ·  ")
                            append(duration)
                        }
                        if (isPlaying) append("  ·  Playing")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onSave) {
                Icon(
                    Icons.Default.PlaylistAdd,
                    contentDescription = "Save to playlist"
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreen(sharedText: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SongStore(context) }
    val playlists = remember { store.loadPlaylists() }
    val existingSongs = remember { store.load() }

    val isReel = remember { LinkResolver.isReelUrl(sharedText) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var isResolving by remember { mutableStateOf(true) }
    var keyConfigured by remember { mutableStateOf(store.apiKey.isNotBlank()) }
    var thumbnailFile by remember { mutableStateOf("") }
    var selectedPlaylistIds by remember {
        mutableStateOf(setOf(playlists.firstOrNull()?.id ?: DEFAULT_PLAYLIST_ID))
    }

    val alreadyIn = existingSongs
        .filter { it.matchesEntry(title, artist) }
        .flatMap { it.playlistIds }
        .toSet()
    val selectableIds = playlists.map { it.id }.filterNot { it in alreadyIn }

    // Sudden changes to the draft (e.g. auto-detected title) can make the
    // selected playlist one that already has the song. Move to a free one.
    LaunchedEffect(alreadyIn) {
        val pruned = selectedPlaylistIds - alreadyIn
        selectedPlaylistIds = when {
            pruned.isNotEmpty() -> pruned
            selectableIds.isNotEmpty() -> setOf(selectableIds.first())
            else -> emptySet()
        }
    }

    LaunchedEffect(sharedText) {
        val info = LinkResolver.resolve(sharedText, store.apiKey)
        keyConfigured = store.apiKey.isNotBlank()
        detail = info.detail
        title = info.title
        artist = info.artist
        thumbnailFile = ThumbnailStore.download(context, info.thumbnailUrl)
        isResolving = false
    }

    val discardThumbnail = {
        ThumbnailStore.delete(context, thumbnailFile)
        thumbnailFile = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Song caught", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp)
        ) {
            Text(
                "Check the details, choose one or more playlists, and save. You can search for it in SimpMusic later.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            if (isResolving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isReel) "Finding the song in this reel…" else "Looking up the song…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(20.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SongThumbnail(fileName = thumbnailFile, size = 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Song name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            PlaylistMultiSelect(
                playlists = playlists,
                selectedIds = selectedPlaylistIds,
                alreadyIn = alreadyIn,
                onToggle = { id ->
                    selectedPlaylistIds = if (id in selectedPlaylistIds) {
                        if (selectedPlaylistIds.size <= 1) selectedPlaylistIds
                        else selectedPlaylistIds - id
                    } else {
                        selectedPlaylistIds + id
                    }
                }
            )

            if (!isResolving && title.isBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    detail.ifBlank {
                        if (keyConfigured)
                            "Couldn't identify it automatically. Type the song name above."
                        else
                            "Add your IGramAPI key in Settings for automatic detection, or type the name above."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        if (title.isBlank() && artist.isBlank()) {
                            Toast.makeText(context, "Enter a song name first", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val targetIds = selectedPlaylistIds.filterNot { it in alreadyIn }
                        if (targetIds.isEmpty()) {
                            Toast.makeText(
                                context,
                                "This song is already saved in all of those playlists",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        val playlistNames = playlists
                            .filter { it.id in targetIds }
                            .joinToString(", ") { it.name }
                        store.add(
                            Song(
                                title = title.trim(),
                                artist = artist.trim(),
                                link = extractUrl(sharedText),
                                date = nowString(),
                                playlistIds = targetIds,
                                thumbnailFile = thumbnailFile
                            )
                        )
                        Toast.makeText(context, "Saved to $playlistNames", Toast.LENGTH_SHORT).show()
                        onDone()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save song")
                }
                TextButton(onClick = {
                    discardThumbnail()
                    onDone()
                }) {
                    Text("Cancel")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistMultiSelect(
    playlists: List<Playlist>,
    selectedIds: Set<String>,
    alreadyIn: Set<String> = emptySet(),
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val allAdded = playlists.isNotEmpty() && playlists.all { it.id in alreadyIn }

    Column(modifier = modifier) {
        Text(
            "Save to playlists",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            playlists.forEach { playlist ->
                val already = playlist.id in alreadyIn
                val selected = !already && playlist.id in selectedIds
                FilterChip(
                    selected = selected,
                    onClick = { onToggle(playlist.id) },
                    enabled = !already,
                    label = { Text(playlist.name) },
                    leadingIcon = if (selected || already) {
                        {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                allAdded -> "This song is already in every playlist."
                alreadyIn.isNotEmpty() ->
                    "Greyed-out playlists already have this song. Tap the others to pick more than one."
                else -> "Tap to pick more than one. A song can live in several playlists."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSongDialog(
    playlists: List<Playlist>,
    songs: List<Song>,
    initialPlaylistId: String,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var selectedPlaylistIds by remember {
        mutableStateOf(
            setOf(
                if (playlists.any { it.id == initialPlaylistId }) {
                    initialPlaylistId
                } else {
                    playlists.firstOrNull()?.id ?: DEFAULT_PLAYLIST_ID
                }
            )
        )
    }

    val alreadyIn = songs
        .filter { it.matchesEntry(title, artist) }
        .flatMap { it.playlistIds }
        .toSet()
    val selectableIds = playlists.map { it.id }.filterNot { it in alreadyIn }
    val targetIds = selectedPlaylistIds.filterNot { it in alreadyIn }

    LaunchedEffect(alreadyIn) {
        val pruned = selectedPlaylistIds - alreadyIn
        selectedPlaylistIds = when {
            pruned.isNotEmpty() -> pruned
            selectableIds.isNotEmpty() -> setOf(selectableIds.first())
            else -> emptySet()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a song") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Song name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                PlaylistMultiSelect(
                    playlists = playlists,
                    selectedIds = selectedPlaylistIds,
                    alreadyIn = alreadyIn,
                    onToggle = { id ->
                        selectedPlaylistIds = if (id in selectedPlaylistIds) {
                            if (selectedPlaylistIds.size <= 1) selectedPlaylistIds
                            else selectedPlaylistIds - id
                        } else {
                            selectedPlaylistIds + id
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title.trim(), artist.trim(), targetIds) },
                enabled = (title.isNotBlank() || artist.isNotBlank()) && targetIds.isNotEmpty()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsDialog(
    currentKey: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var key by remember { mutableStateOf(currentKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column {
                Text(
                    "Paste your IGramAPI key to look up songs automatically when you share an Instagram link. The key stays on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("IGramAPI key") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun extractUrl(text: String): String {
    return Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
        .find(text)?.value?.trimEnd('.', ',', ')', ']') ?: ""
}

private fun nowString(): String {
    return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date())
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Soundmark song", text))
}

private fun searchInSimpMusic(context: Context, song: Song) {
    val query = song.displayName
    if (query.isBlank()) return

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, query)
        setPackage("com.maxrave.simpmusic")
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, query)
            },
            "Search song in…"
        )
        context.startActivity(chooser)
    }
}
