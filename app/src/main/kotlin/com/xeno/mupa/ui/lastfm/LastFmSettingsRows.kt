package com.xeno.mupa.ui.lastfm

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.data.lastfm.LastFmException
import com.xeno.mupa.data.lastfm.LastFmScrobbler
import com.xeno.mupa.ui.screens.settings.LabChevron
import com.xeno.mupa.ui.screens.settings.LabRow
import com.xeno.mupa.ui.screens.settings.LabSwitchRow
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface LastFmAccess {
    fun lastFmScrobbler(): LastFmScrobbler
}

/** Baris Last.fm di Pengaturan. Tidak tampil bila aplikasi dibangun tanpa kunci Last.fm. */
@Composable
internal fun LastFmSettingsRows() {
    if (!LastFmScrobbler.isAvailable) return
    val context = LocalContext.current
    val scrobbler = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, LastFmAccess::class.java).lastFmScrobbler()
    }
    val state by scrobbler.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isDialogOpen by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> Result<*>) {
        if (isBusy) return
        isBusy = true
        problem = null
        scope.launch {
            try {
                action().onFailure { problem = explain(it) }
            } finally {
                isBusy = false
            }
        }
    }

    // Kembali dari peramban: periksa izinnya tanpa perlu menekan apa pun.
    LifecycleResumeEffect(scrobbler) {
        if (scrobbler.state.value.isWaitingForApproval) run { scrobbler.finishSignIn() }
        onPauseOrDispose { }
    }

    LabRow(
        "Last.fm",
        when {
            state.isConnected -> mupaTr("Terhubung sebagai @${state.username}", "Connected as @${state.username}", "已连接 @${state.username}")
            state.isWaitingForApproval -> mupaTr("Menunggu izin di Last.fm", "Waiting for approval on Last.fm", "等待在 Last.fm 上授权")
            else -> mupaTr(id = "Catat lagu yang kamu dengar", en = "Log what you listen to", zh = "记录所听歌曲")
        },
        onClick = {
            problem = null
            isDialogOpen = true
        },
        trailing = { LabChevron() },
    )
    if (state.isConnected) {
        LabSwitchRow(
            mupaTr(id = "Kirim ke Last.fm", en = "Send to Last.fm", zh = "发送到 Last.fm"),
            mupaTr("Lagu yang didengar tanpa internet dikirim belakangan", "Songs played offline are sent later", "离线播放的歌曲会稍后发送"),
            state.scrobbleEnabled,
            scrobbler::setScrobbleEnabled,
        )
    }

    if (isDialogOpen) {
        AlertDialog(
            onDismissRequest = { isDialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Last.fm", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = {
                Text(
                    text = problem ?: when {
                        state.isConnected -> mupaTr("Terhubung sebagai @${state.username}.", "Connected as @${state.username}.", "已连接 @${state.username}。")
                        state.isWaitingForApproval -> mupaTr(
                            "Izinkan Mupa di halaman Last.fm yang terbuka, lalu kembali ke sini.",
                            "Allow Mupa on the Last.fm page that opened, then come back here.",
                            "请在打开的 Last.fm 页面上授权 Mupa，然后返回此处。",
                        )
                        else -> mupaTr(
                            "Mupa membuka Last.fm di peramban untuk meminta izin. Kata sandimu tidak pernah masuk ke Mupa.",
                            "Mupa opens Last.fm in your browser to ask for permission. Mupa never sees your password.",
                            "Mupa 会在浏览器中打开 Last.fm 请求授权，不会接触你的密码。",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                when {
                    state.isConnected -> MupaTextButton(
                        text = mupaTr("Putuskan", "Disconnect", "断开连接"),
                        onClick = {
                            scrobbler.signOut()
                            isDialogOpen = false
                        },
                    )
                    state.isWaitingForApproval -> MupaTextButton(
                        text = mupaTr("Sudah saya izinkan", "I've allowed it", "我已授权"),
                        accent = true,
                        onClick = { run { scrobbler.finishSignIn() } },
                    )
                    else -> MupaTextButton(
                        text = mupaTr("Buka Last.fm", "Open Last.fm", "打开 Last.fm"),
                        accent = true,
                        onClick = {
                            run {
                                scrobbler.startSignIn().mapCatching { url ->
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure { scrobbler.cancelSignIn() }
                            }
                        },
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.isWaitingForApproval && !state.isConnected) {
                        MupaTextButton(
                            text = mupaTr("Ulangi", "Start over", "重新开始"),
                            onClick = {
                                problem = null
                                scrobbler.cancelSignIn()
                            },
                        )
                    }
                    MupaTextButton(text = mupaTr("Tutup", "Close", "关闭"), onClick = { isDialogOpen = false })
                }
            },
        )
    }
}

private fun explain(error: Throwable): String = when {
    error is LastFmException && error.code == LastFmScrobbler.ERROR_NOT_APPROVED_YET ->
        mupaText("Izin belum diberikan di Last.fm.", "Not approved on Last.fm yet.", "尚未在 Last.fm 上授权。")
    error is LastFmException -> error.message.orEmpty()
    else -> mupaText("Last.fm tidak bisa dihubungi. Coba lagi.", "Couldn't reach Last.fm. Try again.", "无法连接 Last.fm，请重试。")
}
