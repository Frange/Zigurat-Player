package com.frange.zigurat.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import com.frange.zigurat.presentation.components.AppIcons
import com.frange.zigurat.presentation.components.PlayerHealth
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frange.zigurat.shared.domain.model.EngineStats

internal val LiveRed = Color(0xFFFF4D4F)
internal val ReplayAmber = Color(0xFFFFB020)

internal fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/**
 * Compact two-row transport bar for live streams.
 * Row 1: channel name, id (+copy), history and network stats. Row 2: live pill, seek track, +-10 s.
 */
@Composable
fun LiveBar(
    name: String,
    id: String,
    program: String? = null,
    onCopyId: () -> Unit,
    timeshift: TimeshiftUiState,
    stats: EngineStats,
    onSeek: (Long) -> Unit,
    onSkip: (Long) -> Unit,
    onGoLive: () -> Unit,
    onCast: () -> Unit,
    health: PlayerHealth = PlayerHealth(),
    bufferSeconds: Int = 3,
    secondActive: Boolean = false,
    pickingSecond: Boolean = false,
    onPickSecond: () -> Unit = {},
    /** "1" / "2" while two videos are open, so each bar can be matched to its video. */
    badge: String? = null,
    /** Cast and add-video-2 buttons (only the main bar carries them). */
    showActions: Boolean = true,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val dragRef = remember { floatArrayOf(Float.NaN) }
    val canSeek = timeshift.canSeek && !timeshift.busy
    val start = timeshift.startMs.toFloat()
    val end = timeshift.endMs.toFloat().coerceAtLeast(start + 1f)
    val shown = (dragging ?: timeshift.positionMs.toFloat()).coerceIn(start, end)
    val behindMs = (end - shown).toLong()
    val isLiveNow = timeshift.isLive && dragging == null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = if (isLiveNow) LiveRed else ReplayAmber

    BoxWithConstraints(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        val compact = maxWidth < 560.dp
        val showSub = maxWidth > 430.dp
        val sub = when {
            timeshift.message != null -> timeshift.message
            !timeshift.supported -> t("no_rewind")
            !timeshift.canSeek -> t("accumulating")
            else -> t("history", formatClock(timeshift.endMs - timeshift.startMs))
        }
        val subColor = if (timeshift.message != null) ReplayAmber else muted
        // Network margin: how many times faster than the stream's own bitrate the data arrives (below 1 it must stall)
        val margin = if (stats.bitrateBps > 0) stats.downloadSpeedKbps * 8000.0 / stats.bitrateBps else -1.0
        val green = Color(0xFF3DDC84)
        val health3 = when {
            health.stalledNow -> LiveRed
            health.aheadMs in 0..1999 -> ReplayAmber
            health.aheadMs >= 2000 -> green
            margin in 0.0..1.0 -> LiveRed
            margin in 1.0..1.3 -> ReplayAmber
            margin > 1.3 -> green
            else -> muted
        }
        val bufferText = buildString {
            if (health.aheadMs >= 0) append(t("buffer_ahead", "%.1f".format(health.aheadMs / 1000.0), bufferSeconds))
            else append(t("buffer_target", bufferSeconds))
            if (margin >= 0) append("  ×%.1f".format(margin))
            if (health.stalls > 0) append("  ⏸ ${health.stalls}")
        }
        val shortBuffer = buildString {
            append(if (health.aheadMs >= 0) "%.1f s".format(health.aheadMs / 1000.0) else "${bufferSeconds} s")
            if (margin >= 0) append(" ×%.1f".format(margin))
            if (health.stalls > 0) append(" ⏸${health.stalls}")
        }
        val statsText = "↓ ${stats.downloadSpeedKbps} KB/s  ↑ ${stats.uploadSpeedKbps}  ● ${stats.peersCount}"
        val seek: @Composable (Modifier) -> Unit = { m ->
            SeekTrack(
                value = shown, start = start, end = end, enabled = canSeek, color = accent,
                onChange = { dragRef[0] = it; dragging = it },
                onFinished = {
                    if (!dragRef[0].isNaN()) onSeek(dragRef[0].toLong())
                    dragRef[0] = Float.NaN
                    dragging = null
                },
                modifier = m
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: name, id, copy, status
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (badge != null) Box(
                    Modifier.size(18.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center
                ) { Text(badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                Text(
                    name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = if (compact) Modifier.weight(1f, fill = false) else Modifier.widthIn(max = 260.dp)
                )
                if (program != null) Text(
                    "· $program", fontSize = 12.sp, maxLines = 1, color = ReplayAmber,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (!compact) SelectionContainer(Modifier.weight(1f, fill = false)) {
                    Text(id, fontSize = 11.sp, maxLines = 1, color = muted)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCopyId).padding(5.dp),
                    contentAlignment = Alignment.Center
                ) { AppIcons.Copy(muted, 14.dp) }
                if (showActions) Row(
                    Modifier.clip(RoundedCornerShape(6.dp))
                        .background(if (pickingSecond) LiveRed.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable(onClick = onPickSecond).padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppIcons.Plus(if (pickingSecond) LiveRed else muted, 14.dp)
                    if (!compact || pickingSecond) Text(
                        when {
                            pickingSecond -> t("pick_second_cancel")
                            secondActive -> t("change_second")
                            else -> t("add_second")
                        },
                        fontSize = 11.sp, color = if (pickingSecond) LiveRed else muted, maxLines = 1
                    )
                }
                if (showActions) Box(
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCast).padding(5.dp),
                    contentAlignment = Alignment.Center
                ) { AppIcons.Cast(muted, 16.dp) }
                Spacer(Modifier.weight(1f))
                if (showSub) Text(sub ?: "", color = subColor, fontSize = 11.sp, maxLines = 1)
                if (!compact) Text("● $bufferText", color = health3, fontSize = 11.sp, maxLines = 1)
                if (!compact) Text(statsText, color = muted, fontSize = 11.sp, maxLines = 1)
            }

            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(isLiveNow, behindMs, enabled = !isLiveNow && !timeshift.busy, onClick = onGoLive)
                    seek(Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkipButton("−10 s", canSeek) { onSkip(-10_000) }
                    SkipButton("+10 s", canSeek && !timeshift.isLive) { onSkip(10_000) }
                    Spacer(Modifier.weight(1f))
                    Text("● $shortBuffer", color = health3, fontSize = 11.sp, maxLines = 1)
                    Text(statsText, color = muted, fontSize = 11.sp, maxLines = 1)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(isLiveNow, behindMs, enabled = !isLiveNow && !timeshift.busy, onClick = onGoLive)
                    seek(Modifier.weight(1f))
                    SkipButton("−10 s", canSeek) { onSkip(-10_000) }
                    SkipButton("+10 s", canSeek && !timeshift.isLive) { onSkip(10_000) }
                }
            }
        }
    }
}

/** Thin video-style seek track: filled up to the thumb, tap or drag to move. */
@Composable
private fun SeekTrack(
    value: Float, start: Float, end: Float, enabled: Boolean, color: Color,
    onChange: (Float) -> Unit, onFinished: () -> Unit, modifier: Modifier
) {
    var widthPx by remember { mutableStateOf(1f) }
    val frac = ((value - start) / (end - start)).coerceIn(0f, 1f)
    fun toValue(x: Float) = start + (x / widthPx).coerceIn(0f, 1f) * (end - start)
    val thumb = 12.dp
    val density = androidx.compose.ui.platform.LocalDensity.current

    Box(
        modifier
            .height(24.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, start, end) {
                if (!enabled) return@pointerInput
                detectTapGestures(onTap = { onChange(toValue(it.x)); onFinished() })
            }
            .pointerInput(enabled, start, end) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { onChange(toValue(it.x)) },
                    onDragEnd = onFinished,
                    onDragCancel = onFinished
                ) { change, _ -> onChange(toValue(change.position.x)) }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.14f)))
        Box(
            Modifier.fillMaxWidth(frac).height(4.dp).clip(RoundedCornerShape(2.dp))
                .background(color.copy(alpha = if (enabled || frac >= 0.99f) 1f else 0.5f))
        )
        if (enabled) {
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((frac * widthPx - with(density) { thumb.toPx() } / 2f).toInt(), 0) }
                    .size(thumb).clip(CircleShape).background(color)
            )
        }
    }
}

@Composable
private fun StatusPill(live: Boolean, behindMs: Long, enabled: Boolean, onClick: () -> Unit) {
    val color = if (live) LiveRed else ReplayAmber
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .width(196.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            if (live) "EN DIRECTO" else "−${formatClock(behindMs)}  · IR A DIRECTO",
            color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

@Composable
private fun SkipButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = if (enabled) 0.08f else 0.03f))
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
