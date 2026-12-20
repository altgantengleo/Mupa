package com.xeno.mupa.ui.spotify

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.data.spotify.MupaSpotifyImporter
import com.xeno.mupa.data.spotify.SpotifyCapturedSession
import kotlinx.coroutines.delay

private val SpotifyAccent = Color(0xFF34D399)
private const val MUPA_BRIDGE = "MupaSpotifyBridge"

@Composable
fun MupaSpotifyConnectDialog(
    onDismiss: () -> Unit,
    viewModel: MupaSpotifyConnectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val quickSyncMessage by viewModel.quickSyncMessage.collectAsStateWithLifecycle()
    val isQuickSyncing by viewModel.isQuickSyncing.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Akun Spotify, 1 = Link Publik
    var linkDraft by rememberSaveable { mutableStateOf("") }

    Dialog(
        onDismissRequest = {
            if (state !is SpotifyConnectUiState.Importing) {
                viewModel.cancelSignIn()
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (state is SpotifyConnectUiState.SigningInWebView) {
                MupaSpotifyWebView(
                    onHeaderCaptured = viewModel::onWebViewHeaderCaptured,
                    onClose = { viewModel.cancelSignIn() },
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    if (state !is SpotifyConnectUiState.Importing) {
                                        viewModel.resetToIdle()
                                        onDismiss()
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Tutup",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Column {
                                Text(
                                    text = "Hubungkan Spotify",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "Impor playlist & Lagu Disukai ke Pustaka Mupa",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    when (val current = state) {
                        SpotifyConnectUiState.Idle -> {
                            MupaSegmentedTabs(
                                items = listOf("Akun Spotify", "Link Publik"),
                                selectedIndex = activeTab,
                                onSelect = { activeTab = it },
                            )

                            if (activeTab == 0) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .mupaThemeCardSurface(MupaRadii.Card)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(SpotifyAccent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (authState.isSignedIn) Icons.Rounded.CheckCircle else Icons.Rounded.CloudSync,
                                                contentDescription = null,
                                                tint = SpotifyAccent,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (authState.isSignedIn) {
                                                    authState.accountName.ifBlank { "Akun Spotify Tersambung" }
                                                } else {
                                                    "Login Web Spotify (Publik & Privat)"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = when {
                                                    authState.isSignedIn && authState.isTokenExpired && authState.canAutoRefresh ->
                                                        "Token akan disegarkan otomatis saat sinkron · ketuk Sync 1-Ketuk"
                                                    authState.isSignedIn && authState.isTokenExpired ->
                                                        "Sesi token perlu disegarkan · ketuk Perbarui Sesi"
                                                    authState.isSignedIn && authState.canAutoRefresh ->
                                                        "Auto-refresh aktif · Search, Beranda & Sync 1-Ketuk"
                                                    authState.isSignedIn ->
                                                        "Aktif untuk Search Spotify, Beranda Personal & Sync 1-Ketuk"
                                                    else ->
                                                        "Aktifkan Search katalog Spotify, Beranda personal, & Sync Playlist/Liked Songs."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (authState.isTokenExpired && !authState.canAutoRefresh) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    Text(
                                        text = "• Sesi disimpan terenkripsi lokal (AES-256-GCM) tanpa API key.\n" +
                                            "• Search Spotify berjalan paralel (timeout 2,5 dtk) dengan metadata bersih & cover HD.\n" +
                                            "• Audio tetap diputar 100% lewat mesin audio Mupa (Offline-First / InnerTube / FLAC).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    if (!quickSyncMessage.isNullOrBlank()) {
                                        Text(
                                            text = quickSyncMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = SpotifyAccent,
                                        )
                                    }

                                    if (authState.isSignedIn) {
                                        Button(
                                            onClick = { viewModel.connectFromSavedSession() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SpotifyAccent,
                                                contentColor = Color.Black,
                                            ),
                                            shape = MupaRadii.Pill,
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Text(
                                                text = "Sync 1-Ketuk Playlist & Liked Songs",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.syncSavedAlbumsAndFollowedArtists() },
                                            enabled = !isQuickSyncing,
                                            shape = MupaRadii.Pill,
                                            modifier = Modifier.fillMaxWidth().height(44.dp),
                                        ) {
                                            Text(
                                                text = if (isQuickSyncing) "Menyinkronkan Album & Artis…" else "Sync Album Tersimpan & Artis Diikuti",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.startAccountSignIn() },
                                                shape = MupaRadii.Pill,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Perbarui Sesi", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.disconnectSpotifyAccount() },
                                                shape = MupaRadii.Pill,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Putuskan", color = MaterialTheme.colorScheme.error, maxLines = 1)
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = { viewModel.startAccountSignIn() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SpotifyAccent,
                                                contentColor = Color.Black,
                                            ),
                                            shape = MupaRadii.Pill,
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Text(
                                                text = "Masuk & Hubungkan Akun Spotify",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .mupaThemeCardSurface(MupaRadii.Card)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(SpotifyAccent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Link,
                                                contentDescription = null,
                                                tint = SpotifyAccent,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Impor Cepat via Link Publik",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Tanpa login! Tempel tautan playlist atau album publik Spotify.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = linkDraft,
                                        onValueChange = { linkDraft = it },
                                        label = { Text("Tautan Spotify") },
                                        placeholder = { Text("https://open.spotify.com/playlist/...") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Button(
                                        onClick = { viewModel.importFromPublicLink(linkDraft) },
                                        enabled = linkDraft.trim().isNotEmpty(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SpotifyAccent,
                                            contentColor = Color.Black,
                                        ),
                                        shape = MupaRadii.Pill,
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text(
                                            text = "Ambil & Impor ke Pustaka",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                            }
                        }

                        is SpotifyConnectUiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CircularProgressIndicator(color = SpotifyAccent)
                                    Text(
                                        text = current.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        is SpotifyConnectUiState.ChoosingPlaylists -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Terhubung${current.accountName?.let { " · $it" }.orEmpty()}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = SpotifyAccent,
                                    )
                                    Text(
                                        text = "Pilih playlist yang ingin diimpor (${current.selectedIds.size} dipilih)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = if (current.selectedIds.size == current.playlists.size) "Batal semua" else "Pilih semua",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(MupaRadii.Pill)
                                        .clickable { viewModel.selectAllPlaylists() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(current.playlists, key = { it.id }) { pl ->
                                    val selected = pl.id in current.selectedIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MupaRadii.Card)
                                            .background(
                                                if (selected) {
                                                    SpotifyAccent.copy(alpha = 0.14f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                },
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) SpotifyAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                                                shape = MupaRadii.Card,
                                            )
                                            .clickable { viewModel.togglePlaylistSelection(pl.id) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (pl.isLiked) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(SpotifyAccent.copy(alpha = 0.20f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Favorite,
                                                    contentDescription = null,
                                                    tint = SpotifyAccent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        } else if (!pl.coverUrl.isNullOrBlank()) {
                                            MupaArtworkBox(
                                                artworkUrl = pl.coverUrl,
                                                contentDescription = pl.name,
                                                size = 44.dp,
                                                shape = RoundedCornerShape(10.dp),
                                                iconSize = 20.dp,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = buildString {
                                                pl.trackCount?.let { append("$it lagu") }
                                                if (!pl.subtitle.isNullOrBlank()) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(pl.subtitle)
                                                }
                                            }.ifEmpty { "Playlist Spotify" }
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) SpotifyAccent else Color.Transparent)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (selected) SpotifyAccent else MaterialTheme.colorScheme.outline,
                                                    shape = CircleShape,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val isLikedSelected = current.playlists.any { it.isLiked && it.id in current.selectedIds }
                            if (isLikedSelected) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MupaRadii.Card)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Tujuan Lagu Disukai Spotify",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    MupaSegmentedTabs(
                                        items = listOf("Favorit Mupa", "Playlist Terpisah"),
                                        selectedIndex = if (current.likedTarget == com.xeno.mupa.data.spotify.SpotifyLikedImportTarget.MUPA_FAVORITES) 0 else 1,
                                        onSelect = { idx ->
                                            viewModel.setLikedImportTarget(
                                                if (idx == 0) {
                                                    com.xeno.mupa.data.spotify.SpotifyLikedImportTarget.MUPA_FAVORITES
                                                } else {
                                                    com.xeno.mupa.data.spotify.SpotifyLikedImportTarget.SEPARATE_PLAYLIST
                                                },
                                            )
                                        },
                                    )
                                }
                            }

                            Button(
                                onClick = { viewModel.importSelectedAccountPlaylists() },
                                enabled = current.selectedIds.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SpotifyAccent,
                                    contentColor = Color.Black,
                                ),
                                shape = MupaRadii.Pill,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text(
                                    text = "Impor ${current.selectedIds.size} Playlist ke Pustaka Mupa",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        is SpotifyConnectUiState.Importing -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .mupaThemeCardSurface(MupaRadii.Card)
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = current.stageLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val fraction = if (current.total > 0) {
                                        (current.done.toFloat() / current.total.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        color = SpotifyAccent,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(MupaRadii.Pill),
                                    )
                                    if (current.currentTrackLabel.isNotBlank()) {
                                        Text(
                                            text = current.currentTrackLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        is SpotifyConnectUiState.Done -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .mupaThemeCardSurface(MupaRadii.Card)
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = SpotifyAccent,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = "Impor Selesai!",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                val summaryDetail = buildString {
                                    val parts = mutableListOf<String>()
                                    if (current.summary.addedToFavoritesCount > 0) {
                                        parts += "${current.summary.addedToFavoritesCount} lagu ke Favorit"
                                    }
                                    if (current.summary.importedPlaylists.isNotEmpty()) {
                                        parts += "${current.summary.importedPlaylists.size} playlist"
                                    }
                                    append(parts.joinToString(" & ").ifEmpty { "${current.summary.totalMatchedTracks} lagu" })
                                    append(" (${current.summary.totalMatchedTracks}/${current.summary.totalSourceTracks} cocok) berhasil disimpan ke Pustaka Mupa.")
                                }
                                Text(
                                    text = summaryDetail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                current.summary.warnings.take(3).forEach { warn ->
                                    Text(
                                        text = "• $warn",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        viewModel.resetToIdle()
                                        onDismiss()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MupaPalette.LogoCharcoal,
                                    ),
                                    shape = MupaRadii.Pill,
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                ) {
                                    Text(
                                        text = "Selesai & Lihat di Pustaka",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }

                        is SpotifyConnectUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .mupaThemeCardSurface(MupaRadii.Card)
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        text = "Gagal Menghubungkan",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = { viewModel.resetToIdle() },
                                    shape = MupaRadii.Pill,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Coba Lagi")
                                }
                            }
                        }

                        SpotifyConnectUiState.SigningInWebView -> Unit
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun MupaSpotifyWebView(
    onHeaderCaptured: (String, String) -> Unit,
    onClose: () -> Unit,
) {
    var mainWebView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var desktopSwitched by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    fun configureSpotifyWebView(wv: WebView, isPopup: Boolean) {
        // WAJIB MATCH_PARENT: tanpa ini Compose AndroidView mengukur WebView setinggi 0px sehingga login Spotify tampil hitam kosong!
        wv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        wv.setBackgroundColor(android.graphics.Color.parseColor("#121212"))
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            useWideViewPort = true
            loadWithOverviewMode = false
            mediaPlaybackRequiresUserGesture = false
            // Hapus "; wv" agar login Spotify & "Continue with Google" tidak diblokir sebagai embedded webview
            userAgentString = userAgentString
                .replace("; wv", "")
                .replace(Regex("""Version/\d+\.\d+\s+"""), "")
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        val bridge = object {
            @JavascriptInterface
            fun onHeader(name: String?, value: String?) {
                if (!name.isNullOrBlank() && !value.isNullOrBlank()) {
                    onHeaderCaptured(name, value)
                }
            }
        }
        wv.addJavascriptInterface(bridge, MUPA_BRIDGE)

        wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                if (!isUserGesture || view == null || resultMsg == null) return false
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                popupWebView?.let { old -> runCatching { old.stopLoading(); old.destroy() } }
                val popup = WebView(view.context).also { configureSpotifyWebView(it, isPopup = true) }
                popupWebView = popup
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                if (window != null && window == popupWebView) {
                    popupWebView = null
                    runCatching { window.destroy() }
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val protectedMedia = request.resources.filter {
                    it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                }
                if (protectedMedia.isNotEmpty()) {
                    request.grant(protectedMedia.toTypedArray())
                } else {
                    request.deny()
                }
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString().orEmpty()
                return !(u.startsWith("https://") || u.startsWith("http://") || u == "about:blank")
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                if (reqUrl.contains("spotify.com", ignoreCase = true)) {
                    request?.requestHeaders?.forEach { (k, v) ->
                        val lower = k.lowercase()
                        if (lower == "authorization" || lower == "client-token" || lower == "app-platform" || lower == "spotify-app-version") {
                            onHeaderCaptured(lower, v)
                        }
                    }
                }
                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!isPopup) isLoading = true
                // Hanya pasang hook di open.spotify.com agar halaman login/captcha accounts.spotify.com tetap 100% murni
                if (url?.startsWith(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN) == true) {
                    view?.evaluateJavascript(MUPA_HOOK_JS, null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!isPopup) isLoading = false
                if (url?.startsWith(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN) == true) {
                    view?.evaluateJavascript(MUPA_HOOK_JS, null)
                    if (desktopSwitched) {
                        view?.evaluateJavascript(SPOTIFY_FIND_QUERIES_JS, null)
                    }
                }
            }
        }
    }

    // Tick periodik: begitu cookie login sp_dc muncul di spotify.com, beralih ke mode desktop & buka /collection/tracks
    // lalu pindai hash GraphQL Pathfinder dari bundle web player Spotify.
    LaunchedEffect(mainWebView) {
        while (true) {
            delay(600L)
            val wv = mainWebView ?: continue
            val currentUrl = wv.url.orEmpty()
            val host = runCatching { Uri.parse(currentUrl).host }.getOrNull().orEmpty()
            if (desktopSwitched) {
                val cookies = CookieManager.getInstance().getCookie(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN).orEmpty()
                cookies.split(';')
                    .firstOrNull { it.substringBefore('=').trim() == "sp_dc" }
                    ?.substringAfter('=')
                    ?.trim()
                    ?.takeIf { it.length >= 16 }
                    ?.let { onHeaderCaptured(SpotifyCapturedSession.MUPA_SP_DC_HEADER, it) }
                if (currentUrl.startsWith(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN)) {
                    wv.evaluateJavascript(MUPA_HOOK_JS, null)
                    wv.evaluateJavascript(SPOTIFY_FIND_QUERIES_JS, null)
                }
            } else if (
                host.endsWith("spotify.com") &&
                host != "accounts.spotify.com" &&
                host != "challenge.spotify.com"
            ) {
                val cookies = CookieManager.getInstance().getCookie(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN).orEmpty()
                val spDcVal = cookies.split(';')
                    .firstOrNull { it.substringBefore('=').trim() == "sp_dc" }
                    ?.substringAfter('=')
                    ?.trim()
                    ?.takeIf { it.length >= 16 }
                if (spDcVal != null) {
                    onHeaderCaptured(SpotifyCapturedSession.MUPA_SP_DC_HEADER, spDcVal)
                    desktopSwitched = true
                    wv.settings.userAgentString = MupaSpotifyImporter.DESKTOP_UA
                    wv.settings.useWideViewPort = true
                    wv.settings.loadWithOverviewMode = true
                    wv.loadUrl(MupaSpotifyImporter.SPOTIFY_LIBRARY_URL)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                popupWebView?.stopLoading()
                popupWebView?.destroy()
                popupWebView = null
            }
            runCatching {
                mainWebView?.stopLoading()
                mainWebView?.destroy()
                mainWebView = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = if (popupWebView != null) "Verifikasi Masuk" else "Masuk ke Spotify",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (desktopSwitched) {
                        "Login berhasil! Sedang membaca pustaka Spotify…"
                    } else {
                        "Masuk seperti biasa; setelah berhasil Mupa akan otomatis membaca playlist-mu."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            IconButton(
                onClick = {
                    val pop = popupWebView
                    if (pop != null) {
                        popupWebView = null
                        runCatching { pop.stopLoading(); pop.destroy() }
                    } else {
                        onClose()
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Batal",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                color = SpotifyAccent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().height(2.5.dp),
            )
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        configureSpotifyWebView(this, isPopup = false)
                        loadUrl(MupaSpotifyImporter.SPOTIFY_LOGIN_URL)
                        mainWebView = this
                    }
                },
            )

            popupWebView?.let { activePopup ->
                androidx.compose.runtime.key(activePopup) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { activePopup },
                    )
                }
            }
        }
    }
}

private val MUPA_HOOK_JS = """
(function() {
  if (window.__mupaSpotifyHooked) return;
  window.__mupaSpotifyHooked = true;
  var wanted = { 'authorization': 1, 'client-token': 1, 'app-platform': 1, 'spotify-app-version': 1 };
  var seen = {};
  var seenCount = 0;
  function report(name, value) {
    try {
      name = String(name).toLowerCase();
      if (!wanted[name] || !value) return;
      var key = name + '|' + value;
      if (seen[key]) return;
      if (seenCount > 200) { seen = {}; seenCount = 0; }
      seen[key] = 1; seenCount++;
      window.$MUPA_BRIDGE.onHeader(name, String(value));
    } catch (e) {}
  }
  function reportQuery(url, body) {
    try {
      url = String(url || '');
      if (url.indexOf('/pathfinder/') < 0) return;
      var addr = new URL(url, location.href);
      var name, hash, variables, post;
      if (typeof body === 'string' && body.charAt(0) === '{') {
        var parsed = JSON.parse(body);
        name = parsed.operationName;
        variables = parsed.variables || {};
        hash = parsed.extensions && parsed.extensions.persistedQuery && parsed.extensions.persistedQuery.sha256Hash;
        post = true;
      } else {
        name = addr.searchParams.get('operationName');
        variables = JSON.parse(addr.searchParams.get('variables') || '{}');
        var ext = JSON.parse(addr.searchParams.get('extensions') || '{}');
        hash = ext.persistedQuery && ext.persistedQuery.sha256Hash;
        post = false;
      }
      if (!name || !hash) return;
      addr.search = '';
      var key = 'q|' + name + '|' + hash;
      if (seen[key]) return;
      seen[key] = 1; seenCount++;
      var q = { name: name, hash: hash, variables: variables, url: addr.toString(), post: post, guessed: false };
      window.$MUPA_BRIDGE.onHeader('${SpotifyCapturedSession.MUPA_QUERY_HEADER}', JSON.stringify(q));
    } catch (e) {}
  }
  function scan(headers) {
    try {
      if (!headers) return;
      if (typeof Headers !== 'undefined' && headers instanceof Headers) {
        headers.forEach(function(v, k) { report(k, v); });
      } else if (Array.isArray(headers)) {
        headers.forEach(function(p) { report(p[0], p[1]); });
      } else if (typeof headers === 'object') {
        Object.keys(headers).forEach(function(k) { report(k, headers[k]); });
      }
    } catch (e) {}
  }
  try {
    var origFetch = window.fetch;
    if (origFetch) {
      window.fetch = function(input, init) {
        try {
          var url = (typeof input === 'string') ? input : (input && input.url);
          if (input && typeof input === 'object' && input.headers) scan(input.headers);
          if (init && init.headers) scan(init.headers);
          reportQuery(url, init && init.body);
        } catch (e) {}
        return origFetch.apply(this, arguments);
      };
    }
  } catch (e) {}
  try {
    var origOpen = XMLHttpRequest.prototype.open;
    var origSet = XMLHttpRequest.prototype.setRequestHeader;
    var origSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function(m, url) {
      try { this.__mupaUrl = url; } catch (e) {}
      return origOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
      report(name, value);
      return origSet.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function(body) {
      reportQuery(this.__mupaUrl, body);
      return origSend.apply(this, arguments);
    };
  } catch (e) {}
  try {
    var origDrm = navigator.requestMediaKeySystemAccess;
    if (origDrm) {
      navigator.requestMediaKeySystemAccess = function(keySystem, configs) {
        return origDrm.apply(navigator, arguments).catch(function(err) {
          if (!configs || !configs.length) throw err;
          return {
            keySystem: keySystem,
            getConfiguration: function() { return configs[0]; },
            createMediaKeys: function() {
              return Promise.resolve({
                createSession: function() { return { generateRequest: function() { return Promise.resolve(); }, close: function() { return Promise.resolve(); } }; },
                setServerCertificate: function() { return Promise.resolve(true); }
              });
            }
          };
        });
      };
    }
  } catch (e) {}
})();
""".trimIndent()

private val SPOTIFY_FIND_QUERIES_JS = """
(function() {
  try {
    // 1. Tangkap accessToken, clientId, isAnonymous & clientVersion dari <script id="session"> / <script id="appServerConfig">
    if (!window.__mupaSessionExtracted) {
      var sessEl = document.getElementById('session');
      var cfgVer = null;
      try {
        var cfgEl = document.getElementById('appServerConfig');
        if (cfgEl && cfgEl.textContent) {
          var cfg = JSON.parse(atob(cfgEl.textContent.trim()));
          if (cfg && cfg.clientVersion) cfgVer = cfg.clientVersion;
        }
      } catch (e) {}
      if (sessEl && sessEl.textContent) {
        try {
          var sJson = JSON.parse(sessEl.textContent);
          if (sJson && sJson.accessToken) {
            window.__mupaSessionExtracted = true;
            window.$MUPA_BRIDGE.onHeader('${SpotifyCapturedSession.MUPA_TOKEN_META_HEADER}', JSON.stringify({
              token: sJson.accessToken,
              clientId: sJson.clientId || null,
              clientVersion: cfgVer,
              anonymous: sJson.isAnonymous === true
            }));
          }
        } catch (e) {}
      }
    }
    if (window.__mupaQueriesDone || window.__mupaQueriesBusy) return;
    var scanned = window.__mupaScanned = window.__mupaScanned || {};
    var sources = [];
    [].forEach.call(document.scripts, function(s) { if (s.src) sources.push(s.src); });
    (performance.getEntriesByType('resource') || []).forEach(function(e) { sources.push(e.name); });
    sources = sources.filter(function(src, i) {
      return /(?:open\.)?spotifycdn\.com\/cdn\/build\/.*\.js/i.test(src) && !scanned[src] && sources.indexOf(src) === i;
    });
    if (!sources.length) return;
    window.__mupaQueriesBusy = true;
    var found = {};
    Promise.all(sources.map(function(src) {
      scanned[src] = true;
      return fetch(src).then(function(r) { return r.text(); }).then(function(text) {
        var re = /"(libraryV\d+|fetchLibraryTracks|fetchPlaylistContents|fetchPlaylist)","query","([0-9a-f]{64})"/g;
        var m;
        while ((m = re.exec(text))) found[m[1]] = m[2];
      }).catch(function() {});
    })).then(function() {
      Object.keys(found).forEach(function(name) {
        var q = { name: name, hash: found[name], url: 'https://api-partner.spotify.com/pathfinder/v2/query', post: true, guessed: true };
        window.$MUPA_BRIDGE.onHeader('${SpotifyCapturedSession.MUPA_QUERY_HEADER}', JSON.stringify(q));
      });
      if (found.fetchLibraryTracks) window.__mupaQueriesDone = true;
      window.__mupaQueriesBusy = false;
    });
  } catch (e) {}
})();
""".trimIndent()
