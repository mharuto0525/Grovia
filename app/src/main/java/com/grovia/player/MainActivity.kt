package com.grovia.player

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Paper = Color(0xFFF1EEE6)
private val Ink = Color(0xFF171717)
private val Muted = Color(0xFF77736C)
private val Pill = Color(0xFFE4E0D8)

class MainActivity : ComponentActivity() {
    private var controller: MediaController? = null
    private var connected by mutableStateOf(false)
    private var hasNotificationAccess by mutableStateOf(false)
    private var playing by mutableStateOf(false)
    private var trackTitle by mutableStateOf("Grovia")
    private var artist by mutableStateOf("音楽を再生してください")
    private var artwork by mutableStateOf<Bitmap?>(null)
    private var durationMs by mutableLongStateOf(0L)
    private var positionMs by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                GroviaScreen(
                    connected = connected,
                    hasNotificationAccess = hasNotificationAccess,
                    playing = playing,
                    trackTitle = trackTitle,
                    artist = artist,
                    artwork = artwork,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    onOpenAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onPlayPause = { togglePlayback() },
                    onPrevious = { controller?.transportControls?.skipToPrevious() },
                    onNext = { controller?.transportControls?.skipToNext() },
                    onSeek = { seekTo(it) },
                    onRefresh = { refreshController() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshController()
    }

    private fun refreshController() {
        val listenerName = ComponentName(this, GroviaNotificationListener::class.java)
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        hasNotificationAccess = enabledListeners.contains(listenerName.flattenToString())

        try {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = manager.getActiveSessions(listenerName)
            controller = sessions.firstOrNull()
            connected = controller != null
            val state = controller?.playbackState?.state
            playing = state == PlaybackState.STATE_PLAYING ||
                state == PlaybackState.STATE_BUFFERING
            val metadata = controller?.metadata
            trackTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: if (connected) "再生中の音楽" else "Grovia"
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: if (connected) "" else if (hasNotificationAccess) {
                    "音楽アプリで曲を再生すると、ここに表示されます。"
                } else {
                    "通知へのアクセスを許可すると、対応する音楽アプリを操作できます。"
                }
            artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            positionMs = controller?.playbackState?.position?.coerceAtLeast(0L) ?: 0L
        } catch (_: SecurityException) {
            controller = null
            connected = false
            playing = false
            trackTitle = "Grovia"
            artist = "通知へのアクセスを許可してください"
            artwork = null
            durationMs = 0L
            positionMs = 0L
        }
    }

    private fun togglePlayback() {
        refreshController()
        val active = controller ?: return
        val state = active.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
            active.transportControls.pause()
        } else {
            active.transportControls.play()
        }
        window.decorView.postDelayed({ refreshController() }, 350)
    }

    private fun seekTo(position: Long) {
        val total = durationMs
        if (total <= 0L) return
        val target = position.coerceIn(0L, total)
        positionMs = target
        controller?.transportControls?.seekTo(target)
    }
}

@Composable
private fun GroviaScreen(
    connected: Boolean,
    hasNotificationAccess: Boolean,
    playing: Boolean,
    trackTitle: String,
    artist: String,
    artwork: Bitmap?,
    durationMs: Long,
    positionMs: Long,
    onOpenAccess: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onRefresh: () -> Unit
) {
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            onRefresh()
            delay(700)
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            rotation.animateTo(
                targetValue = rotation.value + 360f,
                animationSpec = tween(durationMillis = 12000, easing = LinearEasing)
            )
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                VinylRecord(
                    modifier = Modifier.fillMaxWidth(0.92f).aspectRatio(1f),
                    artwork = artwork,
                    rotation = rotation.value,
                    onClick = onPlayPause
                )
                ToneArm(
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp, top = 14.dp)
                        .size(112.dp),
                    needleDown = playing,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onToggle = onPlayPause,
                    onSeek = onSeek
                )
            }

            Text(
                text = if (connected) trackTitle else "Not Connected",
                color = Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = artist,
                color = Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControlPill("Previous", Modifier.weight(1f), onPrevious)
                ControlPill(if (playing) "Pause" else "Play", Modifier.weight(1f), onPlayPause)
                ControlPill("Next", Modifier.weight(1f), onNext)
            }
            if (!hasNotificationAccess) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "通知アクセス設定",
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenAccess).padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun VinylRecord(
    modifier: Modifier,
    artwork: Bitmap?,
    rotation: Float,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier.rotateRecord(rotation).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(color = Ink, radius = radius)
            for (i in 1..13) {
                val r = radius * (0.38f + i * 0.043f)
                drawCircle(
                    color = Color(0xFF3A3A3A).copy(alpha = 0.55f),
                    radius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }
            drawCircle(color = Color(0xFF282828), radius = radius * 0.33f)
            drawCircle(color = Color(0xFF555555), radius = radius * 0.30f)
        }
        if (artwork != null) {
            Image(
                bitmap = artwork.asImageBitmap(),
                contentDescription = "アルバムアート",
                modifier = Modifier.fillMaxWidth(0.31f).aspectRatio(1f).clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth(0.31f).aspectRatio(1f)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFB7B2A7), Color(0xFF77736C)))),
                contentAlignment = Alignment.Center
            ) {
                Text("G", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
            }
        }
        Canvas(Modifier.size(9.dp)) {
            drawCircle(Color(0xFFD9D5CC))
        }
    }
}

private fun Modifier.rotateRecord(degrees: Float): Modifier =
    this.graphicsLayer { rotationZ = degrees }

@Composable
private fun ToneArm(
    modifier: Modifier,
    needleDown: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit
) {
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val armAngle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (needleDown) 12f + progress * 18f else 0f,
        animationSpec = tween(180),
        label = "toneArmAngle"
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                rotationZ = armAngle
                transformOrigin = TransformOrigin(0.70f, 0.12f)
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggle() })
            }
            .pointerInput(durationMs) {
                var dragPosition = positionMs
                detectDragGestures(
                    onDragStart = { dragPosition = positionMs },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (durationMs > 0L) {
                            dragPosition = (dragPosition + (dragAmount.x * durationMs / 140f).toLong())
                                .coerceIn(0L, durationMs)
                            onSeek(dragPosition)
                        }
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                Color(0xFFB8B4AB),
                radius = 10.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.12f)
            )
            drawLine(
                color = Color(0xFF77736C),
                start = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.12f),
                end = androidx.compose.ui.geometry.Offset(w * 0.38f, h * 0.83f),
                strokeWidth = 5.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            drawCircle(
                Color(0xFFB8B4AB),
                radius = 8.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(w * 0.38f, h * 0.83f)
            )
        }
    }
}

@Composable
private fun ControlPill(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.height(36.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Pill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Normal, maxLines = 1)
    }
}
