package com.xeno.mupa.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import com.xeno.mupa.data.recognition.MupaSongRecognizer
import com.xeno.mupa.data.recognition.SongRecognitionPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaGenreCard
import com.xeno.mupa.core.designsystem.component.MupaKineticSavePillButton
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.CatalogRelease
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MupaSongRecognitionSheet(
    onDismiss: () -> Unit,
    onUseMatchedQuery: (String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 0 = Dengarkan Musik (Akustik RAW 3-Window), 1 = Nyanyi / Ucapkan Lirik (Google Speech -> LRCLIB)
    var activeMode by remember { mutableStateOf(0) }
    var attemptNonce by remember { mutableStateOf(0) }
    var phase by remember { mutableStateOf<SongRecognitionPhase>(SongRecognitionPhase.Idle) }
    var voicePartialText by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf("Nyanyikan atau ucapkan sepenggal lirik / judul...") }
    var voiceRms by remember { mutableStateOf(0.15f) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    val googleHumIntent = remember(context) {
        MupaSongRecognizer.buildGoogleSongSearchIntent(context)
    }

    // Minta fokus audio sementara agar musik Mupa otomatis terjeda dan tidak ikut terekam mikrofon
    DisposableEffect(Unit) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        val focusReq = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .build()
        } else {
            null
        }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && focusReq != null) {
                am?.requestAudioFocus(focusReq)
            } else {
                @Suppress("DEPRECATION")
                am?.requestAudioFocus(null, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        }
        onDispose {
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && focusReq != null) {
                    am?.abandonAudioFocusRequest(focusReq)
                }
            }
        }
    }

    // Mode 0: Pengenal Akustik RAW + Multi-Window
    LaunchedEffect(activeMode, attemptNonce) {
        if (activeMode != 0) return@LaunchedEffect
        phase = SongRecognitionPhase.Idle
        MupaSongRecognizer.listenAndRecognize { nextPhase ->
            phase = nextPhase
        }
    }

    // Mode 1: Pengenal Suara / Nyanyi Lirik bawaan Google SpeechRecognizer (langsung cari lirik & lagu di Mupa!)
    DisposableEffect(activeMode, attemptNonce) {
        if (activeMode != 1) return@DisposableEffect onDispose {}
        voicePartialText = ""
        voiceError = null
        voiceStatus = "Nyanyikan atau ucapkan sepenggal lirik / judul..."
        voiceRms = 0.15f
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            voiceError = "Layanan pengenal suara belum tersedia di perangkat ini."
            return@DisposableEffect onDispose {}
        }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    voiceStatus = "Silakan nyanyikan atau ucapkan liriknya..."
                }
                override fun onBeginningOfSpeech() {
                    voiceStatus = "Mendengarkan suaramu..."
                }
                override fun onRmsChanged(rmsdB: Float) {
                    voiceRms = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    voiceStatus = "Mencari lagu yang cocok di Mupa..."
                }
                override fun onError(error: Int) {
                    voiceError = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "Suara belum terdengar jelas. Coba nyanyikan lebih dekat atau pakai Google Hum-to-Search."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Koneksi internet diperlukan untuk mengenali lirik suara."
                        else -> "Gagal mengenali suara (kode $error). Coba lagi."
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull { it.isNotBlank() }?.trim()
                    if (!best.isNullOrBlank()) {
                        voicePartialText = best
                        onUseMatchedQuery(best)
                    } else {
                        voiceError = "Tidak ada kata/lirik yang tertangkap. Coba ulangi."
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                    if (!p.isNullOrBlank()) voicePartialText = p
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            },
        )
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            voiceError = "Gagal membuka mikrofon suara: ${it.message}"
        }
        onDispose {
            runCatching { sr.stopListening() }
            runCatching { sr.destroy() }
        }
    }

    val ampTarget = if (activeMode == 1) {
        if (voiceError != null) 0.12f else voiceRms
    } else {
        when (val p = phase) {
            is SongRecognitionPhase.Listening -> p.amplitude
            is SongRecognitionPhase.Matching -> 0.55f
            else -> 0.15f
        }
    }
    val smoothAmp by animateFloatAsState(
        targetValue = ampTarget,
        animationSpec = tween(130),
        label = "shazamAmp",
    )
    val accent = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Kenali Lagu",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            MupaSegmentedTabs(
                items = listOf("Dengarkan Musik", "Nyanyi / Lirik"),
                selectedIndex = activeMode,
                onSelect = { idx ->
                    if (activeMode != idx) {
                        activeMode = idx
                        attemptNonce++
                    }
                },
                minimal = true,
            )

            if (activeMode == 0) {
                when (val current = phase) {
                    is SongRecognitionPhase.Idle,
                    is SongRecognitionPhase.Listening,
                    is SongRecognitionPhase.Matching -> {
                        Box(
                            modifier = Modifier.size(148.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val rBase = size.minDimension * 0.28f
                                for (ring in 1..3) {
                                    val r = rBase + (ring * 18.dp.toPx()) * (0.65f + 0.55f * smoothAmp)
                                    val alpha = ((0.55f - ring * 0.14f) * (0.5f + smoothAmp * 0.6f)).coerceIn(0.08f, 0.72f)
                                    drawCircle(
                                        color = accent.copy(alpha = alpha),
                                        radius = r.coerceAtMost(size.minDimension * 0.49f),
                                        style = Stroke(width = 1.6.dp.toPx()),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                                    .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        val statusText = when (current) {
                            is SongRecognitionPhase.Listening -> current.status
                            is SongRecognitionPhase.Matching -> current.status
                            else -> "Menyiapkan mikrofon audio mentah..."
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    is SongRecognitionPhase.Matched -> {
                        val m = current.match
                        MupaArtworkBox(
                            artworkUrl = m.artworkUrl,
                            contentDescription = m.title,
                            size = 112.dp,
                            shape = MupaRadii.ArtworkLarge,
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = m.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(m.artist.takeIf { it.isNotBlank() }, m.albumTitle).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaSecondaryButton(
                                text = "Coba Lagi",
                                onClick = { attemptNonce++ },
                                modifier = Modifier.weight(1f),
                            )
                            MupaPrimaryButton(
                                text = "Cari di Mupa",
                                onClick = { onUseMatchedQuery(m.searchQuery) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is SongRecognitionPhase.Failed -> {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MupaSecondaryButton(
                                text = "Nyanyi / Lirik",
                                onClick = {
                                    activeMode = 1
                                    attemptNonce++
                                },
                                modifier = Modifier.weight(1f),
                            )
                            MupaPrimaryButton(
                                text = "Dengarkan Lagi",
                                onClick = { attemptNonce++ },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                // Mode 1: Nyanyi / Ucapkan Lirik (Google SpeechRecognizer -> Pencarian Lirik Mupa)
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rBase = size.minDimension * 0.28f
                        for (ring in 1..3) {
                            val r = rBase + (ring * 16.dp.toPx()) * (0.65f + 0.55f * smoothAmp)
                            val alpha = ((0.55f - ring * 0.14f) * (0.5f + smoothAmp * 0.6f)).coerceIn(0.08f, 0.72f)
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = r.coerceAtMost(size.minDimension * 0.49f),
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                            .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape)
                            .clickable { attemptNonce++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Ulangi dengarkan lirik",
                            tint = accent,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                if (voicePartialText.isNotBlank()) {
                    Text(
                        text = "“$voicePartialText”",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = voiceError ?: voiceStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (voiceError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (voiceError != null) {
                    MupaPrimaryButton(
                        text = "Coba Lagi",
                        onClick = { attemptNonce++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (googleHumIntent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Pill)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                        .clickable {
                            runCatching { context.startActivity(googleHumIntent) }
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Buka Google Hum-to-Search (Senandung / Bersiul)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
