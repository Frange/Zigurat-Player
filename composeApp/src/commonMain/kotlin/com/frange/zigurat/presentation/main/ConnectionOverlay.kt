package com.frange.zigurat.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frange.zigurat.shared.domain.model.EngineStats

private val Ok = Color(0xFF3DDC84)
private val Warn = Color(0xFFFFB020)

private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1_048_576.0)

/**
 * Progress panel shown over the player until the first video frame appears.
 * Reports which stage the connection is in, so a stalled stream can be told apart from a slow one.
 *
 * @param engineUp the local engine answered its health check.
 * @param resolving the engine is still looking the stream up (no playback URL yet).
 */
@Composable
fun ConnectionOverlay(
    engineUp: Boolean,
    resolving: Boolean,
    elapsedSec: Int,
    stats: EngineStats,
    reconnect: Int = 0,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** A plain web stream: there is no engine, so the engine steps are not shown. */
    direct: Boolean = false
) {
    val hasPeers = stats.peersCount > 0
    val hasData = stats.downloadedBytes > 0 || stats.downloadSpeedKbps > 0
    // A channel that is off the air keeps its connection and the old data but nothing new arrives
    var lastBytes by remember { mutableStateOf(-1L) }
    var lastChange by remember { mutableStateOf(System.currentTimeMillis()) }
    if (stats.downloadedBytes != lastBytes || stats.downloadSpeedKbps > 0) { lastBytes = stats.downloadedBytes; lastChange = System.currentTimeMillis() }
    val staleSec = ((System.currentTimeMillis() - lastChange) / 1000).toInt()
    val stalled = !direct && hasPeers && hasData && staleSec >= 12

    data class Step(val label: String, val done: Boolean, val detail: String = "")
    val engineReady = engineUp && !resolving
    val steps = listOf(
        Step(t("step_engine"), engineUp, if (engineUp) t("step_active") else t("step_restarting")),
        Step(t("step_channel"), engineUp && !resolving, if (!engineUp) "" else if (resolving) t("step_locating") else t("step_found")),
        Step(t("step_sources"), hasPeers, if (hasPeers) "${stats.peersCount} peers" else if (engineReady) t("step_searching") else ""),
        Step(
            t("step_data"), hasData,
            if (stalled) t("step_no_new_data", staleSec) else if (hasData) "${stats.downloadSpeedKbps} KB/s · ${mb(stats.downloadedBytes)}" else if (hasPeers) "esperando…" else ""
        ).let { if (stalled) it.copy(done = false) else it },
        Step(t("step_video"), false, if (hasData) t("step_filling") else "")
    )
    val current = steps.indexOfFirst { !it.done }

    val warning = if (direct) null else when {
        !engineUp && elapsedSec >= 8 -> t("conn_engine_down")
        resolving && engineUp && elapsedSec >= 20 -> t("conn_slow")
        engineReady && !hasPeers && elapsedSec >= 45 ->
            t("conn_nopeers", elapsedSec)
        engineReady && !hasPeers && elapsedSec >= 20 ->
            t("conn_nopeers_soft", elapsedSec)
        stalled -> t("conn_stalled")
        hasPeers && !hasData && elapsedSec >= 25 ->
            t("conn_nodata")
        hasData && elapsedSec >= 40 -> t("conn_nostart")
        else -> null
    }

    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
        Text(if (reconnect > 0) t("reconnecting", reconnect, elapsedSec) else t("connecting", elapsedSec), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)

        if (!direct) Column(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            steps.forEachIndexed { i, step ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(9.dp).clip(CircleShape).background(
                            when {
                                step.done -> Ok
                                i == current -> Warn
                                else -> Color.White.copy(alpha = 0.2f)
                            }
                        )
                    )
                    Text(step.label, fontSize = 12.sp, color = Color.White.copy(alpha = if (step.done || i == current) 0.95f else 0.45f),
                        modifier = Modifier.width(60.dp))
                    Text(step.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (warning != null) {
            Text(
                warning, fontSize = 12.sp, color = Warn,
                modifier = Modifier.widthIn(max = 360.dp)
            )
        }

        if (onCancel != null) {
            Box(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onCancel).padding(horizontal = 20.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) { Text(t("cancel"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        }
    }
}
