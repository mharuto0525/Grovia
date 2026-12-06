package com.grovia.player

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Paper = Color(0xFFF1EEE6)
private val Ink = Color(0xFF171717)
private val Muted = Color(0xFF77736C)

class MainActivity : ComponentActivity() {
    private var controller: MediaController? = null
    private var connected by mutableStateOf(false)
    private var playing by mutableStateOf(false)
    private var trackTitle by mutableStateOf("Grovia")
    private var artist by mutableStateOf("音楽を再生してください")
    private var artwork by mutableStateOf<Bitmap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                GroviaScreen(
                    connected = connected,
                    playing = playing,
                    trackTitle = trackTitle,
                    artist = artist,
                    artwork = artwork,
                    onOpenAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onPlayPause = { togglePlayback() },
                    onPrevious = { controller?.transportControls?.skipToPrevious() },
                    onNext = { controller?.transportControls?.skipToNext() },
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
        try {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = manager.getActiveSessions(
                ComponentName(this, GroviaNotificationListener::class.java)
            )
            controller = sessions.firstOrNull()
            connected = controller != null
            val state = controller?.playbackState?.state
            playing = state == android.media.session.PlaybackState.STATE_PLAYING ||
                state == android.media.session.PlaybackState.STATE_BUFFERING
            val metadata = controller?.metadata
            trackTitle = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                ?: if (connected) "再生中の音楽" else "Grovia"
            artist = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
                ?: if (connected) "" else "音楽を再生してください"
            artwork = metadata?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)
        } catch (_: SecurityException) {
            controller = null
            connected = false
            playing = false
            trackTitle = "Grovia"
            artist = "通知へのアクセスを許可してください"
            artwork = null
        }
    }

    private fun togglePlayback() {
        refreshController()
        val active = controller ?: return
        val state = active.playbackState?.state
        if (state == android.media.session.PlaybackState.STATE_PLAYING ||
            state == android.media.session.PlaybackState.STATE_BUFFERING) {
            active.transportControls.pause()
        } else {
            active.transportControls.play()
        }
        window.decorView.postDelayed({ refreshController() }, 350)
    }
}

@Composable
private fun GroviaScreen(
    connected: Boolean,
    playing: Boolean,
    trackTitle: String,
    artist: String,
    artwork: Bitmap?,
    onOpenAccess: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRefresh: () -> Unit
) {
    var rotationTarget by remember { mutableFloatStateOf(0f) }
    val displayedRotation by animateFloatAsState(
        targetValue = rotationTarget,
        animationSpec = tween(
            durationMillis = if (playing) 12000 else 900,
            easing = LinearEasing
        ),
        label = "recordRotation"
    )

    LaunchedEffect(Unit) {
        while (true) {
            onRefresh()
            delay(1200)
        }
    }
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                rotationTarget += 360f
                delay(12000)
            }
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
                    modifier = Modifier.fillMaxWidth(0.92f).aspectRatio(1f).rotate(displayedRotation),
                    artwork = artwork
                )
                ToneArm(
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp, top = 14.dp)
                        .size(112.dp)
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
                text = if (connected) artist else "通知へのアクセスを許可すると、対応する音楽アプリを操作できます。",
                color = Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ControlPill("Previous", Modifier.weight(1f), onPrevious)
                ControlPill(if (playing) "Pause" else "Play", Modifier.weight(1.15f), onPlayPause)
                ControlPill("Next", Modifier.weight(1f), onNext)
            }
            Spacer(Modifier.height(18.dp))
            TextButton(onClick = onOpenAccess) {
                Text("通知アクセス設定", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun VinylRecord(modifier: Modifier, artwork: Bitmap?) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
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

@Composable
private fun ToneArm(modifier: Modifier) {
    Canvas(modifier = modifier) {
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

@Composable
private fun ControlPill(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFE1DDD4),
            contentColor = Ink
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp)
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
