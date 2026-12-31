package com.xeno.mupa.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaStreamIssue

/** Pesan singkat kondisi stream; `null` bila tidak ada yang perlu dijelaskan ke pengguna. */
@Composable
internal fun streamIssueText(issue: MupaStreamIssue): String? = when (issue) {
    MupaStreamIssue.NONE, MupaStreamIssue.RETRYING -> null
    MupaStreamIssue.WAITING_FOR_NETWORK -> mupaTr(
        id = "Menunggu jaringan…",
        en = "Waiting for network…",
        zh = "等待网络…",
    )
    MupaStreamIssue.PLAYING_FROM_PHONE -> mupaTr(
        id = "Internet putus. Memutar lagu dari HP",
        en = "No internet. Playing from this phone",
        zh = "网络已断开，正在播放本机歌曲",
    )
    MupaStreamIssue.SKIPPED_MISSING -> mupaTr(
        id = "Lagu tidak ditemukan, dilewati",
        en = "Song not found, skipped",
        zh = "未找到歌曲，已跳过",
    )
    MupaStreamIssue.FAILED_NETWORK -> mupaTr(
        id = "Jaringan bermasalah",
        en = "Network problem",
        zh = "网络出现问题",
    )
    MupaStreamIssue.FAILED_SOURCE -> mupaTr(
        id = "Lagu ini gagal dimuat",
        en = "Couldn't load this song",
        zh = "无法加载这首歌",
    )
}

@Composable
internal fun streamRetryLabel(): String = mupaTr(id = "Coba lagi", en = "Try again", zh = "重试")

/** Baris pesan pemutar penuh: penjelasan + tombol "Coba lagi" saat pemutaran sudah menyerah. */
@Composable
internal fun MupaStreamIssueRow(
    playerState: MupaPlayerUiState,
    onRetry: () -> Unit,
    maxLines: Int,
    modifier: Modifier = Modifier,
    onDeclineBackup: () -> Unit = { MupaMediaSessionBridge.onDeclineOfflineBackup?.invoke() },
) {
    val message = playerState.errorMessage ?: streamIssueText(playerState.streamIssue) ?: return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mupa_stream_issue"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MupaPalette.CoralSoft,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (playerState.streamIssue.isFailed) {
            TextButton(
                onClick = onRetry,
                colors = ButtonDefaults.textButtonColors(contentColor = MupaPalette.LogoCream),
            ) {
                Text(text = streamRetryLabel(), style = MaterialTheme.typography.labelLarge)
            }
        } else if (playerState.streamIssue == MupaStreamIssue.PLAYING_FROM_PHONE) {
            TextButton(
                onClick = onDeclineBackup,
                colors = ButtonDefaults.textButtonColors(contentColor = MupaPalette.LogoCream),
            ) {
                Text(text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
