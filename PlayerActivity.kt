package com.awmrich.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val prefs = getSharedPreferences("resume", Context.MODE_PRIVATE)

        // Videos opened from other apps ("Open with") or from our own list
        val uris = intent.getStringArrayListExtra("uris")
            ?: listOfNotNull(intent.data?.toString()).let { ArrayList(it) }
        val titles = intent.getStringArrayListExtra("titles") ?: ArrayList()
        val start = intent.getIntExtra("start", 0).coerceIn(0, (uris.size - 1).coerceAtLeast(0))
        if (uris.isEmpty()) {
            finish()
            return
        }

        val exo = ExoPlayer.Builder(this).build()
        player = exo
        val items = uris.mapIndexed { i, u ->
            MediaItem.Builder()
                .setUri(u)
                .setMediaId(u)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(titles.getOrNull(i) ?: "Video").build()
                )
                .build()
        }
        exo.setMediaItems(items, start, prefs.getLong(uris[start], 0L))
        exo.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Resume the next video where it was last stopped
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
                val saved = mediaItem?.mediaId?.let { prefs.getLong(it, 0L) } ?: 0L
                if (saved > 0L) exo.seekTo(saved)
            }
        })
        exo.prepare()
        exo.playWhenReady = true

        setContent { PlayerScreen(this, exo) }
    }

    private fun saveProgress() {
        val p = player ?: return
        val item = p.currentMediaItem ?: return
        val prefs = getSharedPreferences("resume", Context.MODE_PRIVATE)
        val pos = p.currentPosition
        val dur = p.duration
        if (dur > 0 && pos >= dur - 3000) prefs.edit().remove(item.mediaId).apply()
        else prefs.edit().putLong(item.mediaId, pos).apply()
    }

    override fun onPause() {
        saveProgress()
        player?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        saveProgress()
        player?.release()
        player = null
        super.onDestroy()
    }
}

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f, 4f)
private val ASPECTS = listOf("Fit", "Fill", "16:9", "4:3")

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(activity: Activity, player: ExoPlayer) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var title by remember { mutableStateOf(player.mediaMetadata.title?.toString() ?: "") }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var aspect by remember { mutableStateOf(0) }
    var scale by remember { mutableFloatStateOf(1f) }
    var overlay by remember { mutableStateOf<String?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    var aspectMenu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var orientationMode by remember { mutableStateOf(0) }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onMediaMetadataChanged(m: MediaMetadata) { title = m.title?.toString() ?: "" }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                title = mediaItem?.mediaMetadata?.title?.toString() ?: ""
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    // Update seek bar
    LaunchedEffect(player) {
        while (true) {
            if (!dragging) {
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0L)
            }
            delay(300)
        }
    }

    // Auto-hide controls
    LaunchedEffect(showControls, isPlaying, locked) {
        if (showControls && isPlaying) {
            delay(4000)
            showControls = false
        }
    }

    // Hide overlay text shortly after a gesture
    LaunchedEffect(overlay) {
        if (overlay != null) {
            delay(900)
            overlay = null
        }
    }

    fun setSpeed(s: Float) {
        speed = s
        player.playbackParameters = PlaybackParameters(s)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // pinch to zoom (2 fingers only)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                scale = (scale * zoom).coerceIn(1f, 4f)
                                overlay = "Zoom ${(scale * 100).roundToInt()}%"
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            // taps: single = show/hide controls, double = skip 10s, long press = 2x
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = { offset ->
                        if (!locked) {
                            if (offset.x < size.width / 2) {
                                player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                                overlay = "- 10 s"
                            } else {
                                player.seekTo(
                                    (player.currentPosition + 10_000)
                                        .coerceAtMost(player.duration.coerceAtLeast(0))
                                )
                                overlay = "+ 10 s"
                            }
                        }
                    },
                    onLongPress = {
                        if (!locked) {
                            player.playbackParameters = PlaybackParameters(2f)
                            overlay = "2x speed"
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (!locked) player.playbackParameters = PlaybackParameters(speed)
                    }
                )
            }
            // swipe: left side brightness, right side volume, horizontal seek
            .pointerInput(locked) {
                if (locked) return@pointerInput
                var mode = 0 // 0 none, 1 seek, 2 volume, 3 brightness
                var total = androidx.compose.ui.geometry.Offset.Zero
                var startX = 0f
                var startPos = 0L
                var seekTarget = 0L
                var volume = 0f
                var brightness = 0.5f
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                detectDragGestures(
                    onDragStart = { o ->
                        mode = 0
                        total = androidx.compose.ui.geometry.Offset.Zero
                        startX = o.x
                        startPos = player.currentPosition
                        seekTarget = startPos
                        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                        val b = activity.window.attributes.screenBrightness
                        brightness = if (b < 0) 0.5f else b
                    },
                    onDragEnd = {
                        if (mode == 1) player.seekTo(seekTarget)
                        mode = 0
                    },
                    onDragCancel = { mode = 0 }
                ) { change, drag ->
                    change.consume()
                    total += drag
                    if (mode == 0 && (abs(total.x) > 24f || abs(total.y) > 24f)) {
                        mode = if (abs(total.x) > abs(total.y)) 1
                        else if (startX < size.width / 2f) 3 else 2
                    }
                    when (mode) {
                        1 -> {
                            val dur = player.duration.coerceAtLeast(0L)
                            seekTarget = (startPos + (total.x * 90).toLong()).coerceIn(0L, dur)
                            overlay = formatDuration(seekTarget) + " / " + formatDuration(dur)
                        }
                        2 -> {
                            val v = (volume - total.y / size.height * maxVol * 1.3f)
                                .coerceIn(0f, maxVol.toFloat())
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.roundToInt(), 0)
                            overlay = "Volume ${(v / maxVol * 100).roundToInt()}%"
                        }
                        3 -> {
                            val b = (brightness - total.y / size.height * 1.3f).coerceIn(0.02f, 1f)
                            val lp = activity.window.attributes
                            lp.screenBrightness = b
                            activity.window.attributes = lp
                            overlay = "Brightness ${(b * 100).roundToInt()}%"
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Video surface
        val boxModifier = when (aspect) {
            2 -> Modifier.aspectRatio(16f / 9f)
            3 -> Modifier.aspectRatio(4f / 3f)
            else -> Modifier.fillMaxSize()
        }
        val exoPlayer = player
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setPlayer(exoPlayer)
                }
            },
            update = { view ->
                view.resizeMode = when (aspect) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2, 3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = boxModifier.graphicsLayer(scaleX = scale, scaleY = scale)
        )

        // Gesture feedback
        overlay?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier
                    .background(Color(0xAA000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        if (locked) {
            if (showControls) {
                IconButton(
                    onClick = { locked = false },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(16.dp)
                        .background(Color(0x99000000), RoundedCornerShape(50))
                ) { Icon(Icons.Default.Lock, contentDescription = "Unlock", tint = Color.White) }
            }
        } else if (showControls) {
            // Top bar
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                Text("${speed}x", color = Color.White, fontSize = 14.sp)
            }

            // Bottom controls
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(if (dragging) dragValue.toLong() else position), color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = (if (dragging) dragValue else position.toFloat()),
                        onValueChange = { dragging = true; dragValue = it },
                        onValueChangeFinished = {
                            player.seekTo(dragValue.toLong())
                            position = dragValue.toLong()
                            dragging = false
                        },
                        valueRange = 0f..(duration.coerceAtLeast(1L)).toFloat(),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text(formatDuration(duration), color = Color.White, fontSize = 12.sp)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { locked = true; showControls = true }) {
                        Icon(Icons.Default.LockOpen, contentDescription = "Lock", tint = Color.White)
                    }
                    IconButton(onClick = { player.seekToPreviousMediaItem() }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                    }
                    IconButton(onClick = { if (isPlaying) player.pause() else player.play() }) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause", tint = Color.White
                        )
                    }
                    IconButton(onClick = { player.seekToNextMediaItem() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { speedMenu = true }) {
                            Icon(Icons.Default.Speed, contentDescription = "Speed", tint = Color.White)
                        }
                        DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                            SPEEDS.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text("${s}x" + if (s == speed) "  ✓" else "") },
                                    onClick = { setSpeed(s); speedMenu = false }
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { aspectMenu = true }) {
                            Icon(Icons.Default.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White)
                        }
                        DropdownMenu(expanded = aspectMenu, onDismissRequest = { aspectMenu = false }) {
                            ASPECTS.forEachIndexed { i, name ->
                                DropdownMenuItem(
                                    text = { Text(name + if (i == aspect) "  ✓" else "") },
                                    onClick = { aspect = i; scale = 1f; aspectMenu = false }
                                )
                            }
                        }
                    }
                    IconButton(onClick = {
                        orientationMode = (orientationMode + 1) % 3
                        activity.requestedOrientation = when (orientationMode) {
                            1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                        }
                        overlay = when (orientationMode) {
                            1 -> "Landscape"
                            2 -> "Portrait"
                            else -> "Auto rotate"
                        }
                    }) {
                        Icon(Icons.Default.ScreenRotation, contentDescription = "Rotate", tint = Color.White)
                    }
                }
            }
        }
    }
}
