package com.saydlawy.sahab.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.util.findActivity
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Advanced touch gestures for phone/tablet playback (disabled on TV and in PiP):
 * - Left vertical drag: screen brightness
 * - Right vertical drag: media volume
 * - Double tap left/right: seek -10s / +10s
 * - Double tap center: play/pause
 * - Single tap: toggle controls overlay
 */
@Composable
fun TouchGestureOverlay(
    enabled: Boolean,
    onSingleTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var hudText by remember { mutableStateOf<String?>(null) }
    var hudPing by remember { mutableIntStateOf(0) }
    var dragIsLeft by remember { mutableStateOf(true) }
    var currentBrightness by remember { mutableFloatStateOf(0.5f) }
    var currentVolumeFrac by remember { mutableFloatStateOf(0.5f) }

    LaunchedEffect(hudPing) {
        if (hudPing > 0) {
            delay(1_100L)
            hudText = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = offset.x / w
                        when {
                            ratio < 0.35f -> {
                                onDoubleTapLeft()
                                hudText = "⏪ -10 ث"
                                hudPing++
                            }
                            ratio > 0.65f -> {
                                onDoubleTapRight()
                                hudText = "+10 ث ⏩"
                                hudPing++
                            }
                            else -> {
                                onDoubleTapCenter()
                                hudText = "⏯ تشغيل / إيقاف"
                                hudPing++
                            }
                        }
                    },
                )
            }
            .pointerInput(enabled) {
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragIsLeft = startOffset.x < w * 0.5f
                        if (dragIsLeft) {
                            val lp = activity?.window?.attributes
                            val existing = lp?.screenBrightness ?: -1f
                            currentBrightness = if (existing in 0f..1f) existing else 0.5f
                        } else if (audioManager != null) {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            currentVolumeFrac = curVol.toFloat() / maxVol.toFloat()
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val delta = -dragAmount / (h * 0.75f)
                        if (dragIsLeft) {
                            currentBrightness = (currentBrightness + delta).coerceIn(0.05f, 1f)
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = currentBrightness
                                win.attributes = lp
                            }
                            hudText = "☀️ ${(currentBrightness * 100f).roundToInt()}%"
                            hudPing++
                        } else if (audioManager != null) {
                            currentVolumeFrac = (currentVolumeFrac + delta).coerceIn(0f, 1f)
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val targetVol = (currentVolumeFrac * maxVol).roundToInt().coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                            val pct = ((targetVol.toFloat() / maxVol.toFloat()) * 100f).roundToInt()
                            hudText = if (targetVol == 0) "🔇 0%" else "🔊 $pct%"
                            hudPing++
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = hudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0B0E14))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = hudText.orEmpty(),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
