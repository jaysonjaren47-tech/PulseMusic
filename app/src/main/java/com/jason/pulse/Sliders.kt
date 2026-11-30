package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

/** A slim slider in the iOS style: rounded track, filled part and a round handle. */
@Composable
fun PulseSlider(
    value: Float,
    min: Float,
    max: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = colors.accent,
    trackHeight: Dp = 6.dp,
    onFinished: () -> Unit = {},
) {
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onFinished)
    var widthPx by remember { mutableStateOf(1f) }
    val thumb = 18.dp
    val thumbPx = with(LocalDensity.current) { thumb.toPx() }
    val frac = if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f) else 0f
    Box(
        modifier.fillMaxWidth().height(34.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(min, max) {
                detectTapGestures { off ->
                    val f = ((off.x - thumbPx / 2) / (size.width - thumbPx)).coerceIn(0f, 1f)
                    change(min + f * (max - min))
                    finished()
                }
            }
            .pointerInput(min, max) {
                detectHorizontalDragGestures(
                    onDragEnd = { finished() },
                    onDragCancel = { finished() },
                ) { c, _ ->
                    c.consume()
                    val f = ((c.position.x - thumbPx / 2) / (size.width - thumbPx)).coerceIn(0f, 1f)
                    change(min + f * (max - min))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(trackHeight / 2)).background(colors.surfaceHigh))
        Box(
            Modifier.width(with(LocalDensity.current) { (thumbPx / 2 + frac * (widthPx - thumbPx)).toDp() })
                .height(trackHeight).clip(RoundedCornerShape(trackHeight / 2)).background(color),
        )
        Box(
            Modifier.offset { IntOffset((frac * (widthPx - thumbPx)).toInt(), 0) }
                .size(thumb).clip(CircleShape).background(Color.White),
        )
    }
}

/** Progress bar of the song with the times underneath. */
@Composable
fun SeekBar(modifier: Modifier = Modifier, color: Color = colors.accent) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val duration = PlayerState.durationMs.coerceAtLeast(1L)
    val shown = drag ?: PlayerState.positionMs.toFloat()
    Column(modifier) {
        PulseSlider(
            value = shown, min = 0f, max = duration.toFloat(),
            onChange = { drag = it },
            onFinished = {
                val d = drag
                if (d != null) PulseEngine.seekTo(d.toLong())
                drag = null
            },
            color = color,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(formatTime(shown.toLong()), color = colors.secondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("-" + formatTime((duration - shown.toLong()).coerceAtLeast(0L)), color = colors.secondary, fontSize = 12.sp)
        }
    }
}

/** The dancing bars. */
@Composable
fun VisualizerBars(modifier: Modifier = Modifier, color: Color = Color(PlayerState.accent)) {
    DisposableEffect(Unit) {
        Viz.acquire()
        onDispose { Viz.release() }
    }
    LaunchedEffect(PlayerState.isPlaying) { Viz.refresh() }
    val bars = Viz.bars
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth()) {
        val n = bars.size
        val gap = size.width / n
        val bw = gap * 0.56f
        for (i in 0 until n) {
            val v = if (PlayerState.isPlaying) bars[i].coerceIn(0.05f, 1f) else 0.05f
            val h = size.height * v
            drawRoundRect(
                color = color.copy(alpha = 0.55f + 0.45f * v),
                topLeft = androidx.compose.ui.geometry.Offset(i * gap + (gap - bw) / 2, size.height - h),
                size = androidx.compose.ui.geometry.Size(bw, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2, bw / 2),
            )
        }
    }
}
