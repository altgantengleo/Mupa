package com.xeno.mupa.ui.mix

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.mix.DailyMix
import com.xeno.mupa.data.offline.DownloadStatus
import com.xeno.mupa.data.offline.MobileDownloadRequest
import kotlinx.coroutines.delay

/** Yang bisa dilakukan dari halaman mix. */
internal class DailyMixActions(
    val onPlay: (List<Track>, Int) -> Unit,
    val onRefresh: (String) -> Unit,
    val onSave: (name: String, tracks: List<Track>) -> Unit,
    val onDownload: (List<Track>) -> Unit,
    val onMore: (Track) -> Unit,
    val onPlayNext: (Track) -> Unit,
    val onAddToQueue: (Track) -> Unit,
    val onOpened: (String) -> Unit,
    val onClosed: () -> Unit,
)

/** Isi mix di atas Beranda. Harus selalu dipasang, supaya urutan tombol kembali tetap di bawah pemutar. */
@Composable
internal fun DailyMixPage(
    page: DailyMixPageState,
    mixes: List<DailyMix>,
    refreshingId: String?,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    isOffline: Boolean,
    playingTrackId: String?,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    isPlayerOpen: () -> Boolean,
    actions: DailyMixActions,
    modifier: Modifier = Modifier,
) {
    val index = mixes.indexOfFirst { it.id == page.shownId }
    // Saat menutup, isi terakhir tetap dipakai walau mix-nya sudah berganti hari.
    var last by remember { mutableStateOf<Pair<Int, DailyMix>?>(null) }
    val current = mixes.getOrNull(index)
    if (current != null && page.isOpen && last?.second !== current) last = index to current
    val shown = last?.takeIf { it.second.id == page.shownId }
    val mix = shown?.second
    var shuffled by remember(mix?.id, mix?.version) { mutableStateOf<List<Track>?>(null) }
    val tracks = remember(mix, shuffled) {
        val all = mix?.tracks.orEmpty()
        val order = shuffled ?: return@remember all
        // Lagu yang ditambahkan sesudah diacak masuk di akhir.
        val byId = all.associateBy { it.id }
        val kept = order.mapNotNull { byId[it.id] }
        kept + (all - kept.toSet())
    }
    val close by rememberUpdatedState { page.close(mix, tracks) }

    val open by rememberUpdatedState(actions)
    LaunchedEffect(page.isOpen, page.shownId) {
        val id = page.shownId
        if (page.isOpen && id != null) {
            // Mencari lagu baru bisa mengubah isi mix; tunggu sampulnya mendarat dulu.
            if (page.isMoving) delay(700)
            open.onOpened(id)
        } else if (!page.isOpen) {
            open.onClosed()
        }
    }
    BackHandler(enabled = page.isOpen && !isPlayerOpen()) { close() }

    val density = LocalDensity.current
    page.rowArtCentre = with(density) { ROW_ART_CENTRE.toPx() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(KeepPullInside)
            .onGloballyPositioned {
                page.root = it
                page.motion.width = it.size.width.toFloat()
                page.motion.height = it.size.height.toFloat()
                page.motion.rowX = with(density) { (MupaSpacing.ScreenHorizontal + ROW_ART_START).toPx() }
            },
    ) {
        if (mix == null) return@Box
        val context = LocalContext.current
        val covers = remember(page.flying) {
            val rowArtPx = with(density) { MixMotion.ROW_ART.dp.roundToPx().coerceIn(96, 384) }.coerceAtMost(MupaHyperEngineConfig.artworkMaxDecodePx)
            MixCoverCanvas(page.flying, density.density, rowArtPx, context)
        }
        LaunchedEffect(covers) { covers.loadMissing(context) }
        val currentCovers by rememberUpdatedState(covers)
        LaunchedEffect(page.isMoving) {
            var before = 0L
            while (page.isMoving) {
                withFrameNanos { now ->
                    val seconds = if (before == 0L) 0f else ((now - before) / 1e9f).coerceIn(0f, 0.034f)
                    before = now
                    currentCovers.step(seconds)
                    page.onFrame(seconds)
                }
            }
        }
        val accent = mixColors(shown.first).first
        val base = MaterialTheme.colorScheme.background
        val glow = remember(accent) { Brush.verticalGradient(0f to accent.copy(alpha = 0.26f), 0.55f to Color.Transparent) }
        Box(
            Modifier
                .fillMaxSize()
                // Langsung ke layar dengan warna transparan: lapisan setengah transparan sebesar layar itu mahal.
                .drawBehind {
                    val shown = if (page.isMoving) page.progress() else 1f
                    drawRect(base, alpha = shown)
                    drawRect(glow, alpha = shown)
                },
        )
        if (page.hasList) {
            MixList(page, mix, tracks, refreshingId == mix.id, offlineTrackIds, downloads, isOffline, playingTrackId, stripArtistName, contentPadding, actions, onBack = { close() }, onShuffle = {
                val pool = playable(tracks, offlineTrackIds, isOffline)
                val order = pool.shuffled()
                shuffled = order + (tracks - order.toSet())
                actions.onPlay(order, 0)
            })
        }
        if (page.isMoving) {
            val placeholder = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
            Spacer(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        page.frame
                        page.followTouch()
                        covers.draw(drawContext.canvas.nativeCanvas, page.motion, placeholder)
                    },
            )
            // Tulisan kartu memudar di atas sampul, jadi frame pertama persis sama dengan kartunya.
            Box(
                Modifier
                    .size(168.dp, 206.dp)
                    .clearAndSetSemantics {}
                    .graphicsLayer {
                        page.frame
                        alpha = (1f - page.progress() * if (page.isOpen) 4f else 7f).coerceIn(0f, 1f)
                        translationX = page.motion.cardX
                        translationY = page.motion.cardY
                        shape = CardShape
                        clip = true
                    },
            ) {
                DailyMixCardText(shown.first, mix, onPlay = {})
            }
        }
    }
}

private fun DailyMixPageState.progress(): Float {
    frame
    return motion.page.coerceIn(0f, 1f)
}

/** Tanpa internet hanya lagu yang ada di HP yang diputar; bila belum ada satu pun, semuanya dicoba. */
private fun playable(tracks: List<Track>, offlineTrackIds: Set<String>, isOffline: Boolean): List<Track> =
    if (!isOffline) tracks else tracks.filter { it.isOnDevice(offlineTrackIds) }.ifEmpty { tracks }

private fun Track.isOnDevice(offlineTrackIds: Set<String>) = sourceType == AudioSourceType.LOCAL || id in offlineTrackIds

@Composable
private fun MixList(
    page: DailyMixPageState,
    mix: DailyMix,
    tracks: List<Track>,
    isRefreshing: Boolean,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    isOffline: Boolean,
    playingTrackId: String?,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    actions: DailyMixActions,
    onBack: () -> Unit,
    onShuffle: () -> Unit,
) {
    val missing = remember(tracks, offlineTrackIds) { tracks.filterNot { it.isOnDevice(offlineTrackIds) } }
    var isSaved by remember(mix.id, mix.day, mix.version) { mutableStateOf(false) }
    LazyColumn(
        state = page.list,
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        modifier = Modifier.fillMaxSize().testTag("daily_mix_list"),
    ) {
        if (page.readyRows >= 0) item(key = "mix_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .graphicsLayer {
                        page.frame
                        val shown = if (page.isMoving) page.motion.head else 1f
                        alpha = shown
                        translationY = (1f - shown) * -14.dp.toPx()
                    },
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MupaGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = mupaTr("Kembali", "Back", "返回"),
                        onClick = onBack,
                    )
                    MupaGlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = mupaTr("Segarkan mix", "Refresh mix", "刷新混音"),
                        onClick = { if (!isRefreshing) actions.onRefresh(mix.id) },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (mix.reasonArtist.isNotEmpty()) {
                        Text(
                            text = mupaTr(
                                "Karena kamu sering memutar ${mix.reasonArtist}",
                                "Because you often play ${mix.reasonArtist}",
                                "因为你常听 ${mix.reasonArtist}",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = when {
                            isRefreshing -> mupaTr("Menyusun ulang mix", "Rebuilding this mix", "正在重新生成")
                            isOffline -> mupaTr(
                                "Tanpa internet, ${tracks.size - missing.size} dari ${tracks.size} lagu ada di HP",
                                "Offline, ${tracks.size - missing.size} of ${tracks.size} songs are on this phone",
                                "离线，${tracks.size} 首中有 ${tracks.size - missing.size} 首在本机",
                            )
                            else -> mupaTr(
                                "${tracks.size} lagu. Berganti besok jam 04.00",
                                "${tracks.size} songs. Changes tomorrow at 4 AM",
                                "${tracks.size} 首歌曲，明天 04:00 更新",
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MupaAppleActionButton(
                        text = mupaTr("Putar", "Play", "播放"),
                        icon = Icons.Rounded.PlayArrow,
                        filledPrimary = true,
                        onClick = { actions.onPlay(playable(tracks, offlineTrackIds, isOffline), 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleActionButton(
                        text = mupaTr("Acak", "Shuffle", "随机"),
                        icon = Icons.Rounded.Shuffle,
                        onClick = onShuffle,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val date = remember { java.time.LocalDate.now().let { "${it.dayOfMonth}/${it.monthValue}" } }
                    MupaAppleTonalPill(
                        label = if (isSaved) mupaTr("Tersimpan", "Saved", "已保存") else mupaTr("Simpan", "Save", "保存"),
                        leadingIcon = if (isSaved) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                        selected = false,
                        onClick = {
                            if (!isSaved) actions.onSave("${mix.title} $date", tracks)
                            isSaved = true
                        },
                    )
                    MupaAppleTonalPill(
                        label = travelLabel(travelState(missing, downloads), ready = tracks.size - missing.size, total = tracks.size),
                        leadingIcon = if (missing.isEmpty()) Icons.Rounded.Check else Icons.Rounded.DownloadForOffline,
                        selected = false,
                        onClick = { if (missing.any { it.id !in downloads }) actions.onDownload(missing) },
                    )
                }
            }
        }
        val ready = if (page.readyRows >= tracks.size) tracks else tracks.subList(0, page.readyRows.coerceAtLeast(0))
        itemsIndexed(ready, key = { _, track -> track.id }) { i, track ->
            val display = remember(track, stripArtistName) { TrackDisplayRules.formatTrack(track, stripArtistName) }
            val isDimmed = isOffline && !track.isOnDevice(offlineTrackIds)
            MupaTrackRow(
                title = display.title,
                subtitle = display.subtitle,
                durationText = display.durationText.takeIf { track.durationMs > 0L },
                artworkUrl = track.artworkUrl,
                isPlaying = track.id == playingTrackId,
                onClick = { actions.onPlay(tracks, i) },
                onMoreClick = { actions.onMore(track) },
                onSwipePlayNext = { actions.onPlayNext(track) },
                onSwipeAddToQueue = { actions.onAddToQueue(track) },
                modifier = Modifier
                    .animateItem(fadeInSpec = null)
                    .graphicsLayer {
                        val isMoving = page.isMoving
                        if (isMoving) page.frame
                        val shown = if (isMoving) page.motion.rowAlpha(i) else 1f
                        // Tanpa lapisan terpisah per baris selama animasi.
                        compositingStrategy = if (isMoving) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
                        alpha = shown * if (isDimmed) 0.42f else 1f
                    },
            )
        }
    }
}

/** Seberapa siap sebuah mix dibawa bepergian tanpa internet. */
internal sealed interface TravelState {
    data object Ready : TravelState
    data object WaitingForWifi : TravelState
    data object Downloading : TravelState
    data class Missing(val estimatedMb: Int) : TravelState
}

internal fun travelState(missing: List<Track>, downloads: Map<String, DownloadStatus>): TravelState {
    val left = missing.filter { it.id !in downloads }
    return when {
        missing.isEmpty() -> TravelState.Ready
        left.isNotEmpty() -> TravelState.Missing(MobileDownloadRequest(left).estimatedMb)
        missing.all { downloads[it.id] == DownloadStatus.WAITING_WIFI } -> TravelState.WaitingForWifi
        else -> TravelState.Downloading
    }
}

@Composable
internal fun travelLabel(state: TravelState, ready: Int, total: Int): String = when (state) {
    TravelState.Ready -> mupaTr("Siap jalan", "Ready to go", "可离线出行")
    TravelState.WaitingForWifi -> mupaTr("Menunggu Wi-Fi", "Waiting for Wi-Fi", "等待 Wi-Fi")
    TravelState.Downloading -> mupaTr("Menyiapkan $ready/$total", "Preparing $ready/$total", "准备中 $ready/$total")
    is TravelState.Missing -> mupaTr("Siap Jalan · ±${state.estimatedMb} MB", "Travel ready · ~${state.estimatedMb} MB", "离线准备 · 约 ${state.estimatedMb} MB")
}

/**
 * Selama mix terbuka, pembaca layar hanya membaca halaman mix. Dipisah dari Beranda supaya ketukan kartu tidak
 * menyusun ulang seluruh Beranda tepat di frame pertama animasi.
 */
@Composable
internal fun BehindDailyMix(page: DailyMixPageState, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().then(if (page.isOpen) Modifier.clearAndSetSemantics {} else Modifier)) { content() }
}

/** Tarikan di ujung daftar mix tidak diteruskan ke tarik-untuk-segarkan milik Beranda. */
private object KeepPullInside : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(0f, available.y.coerceAtLeast(0f))
}

internal const val CARD_RADIUS = 14
private val CardShape = androidx.compose.foundation.shape.RoundedCornerShape(CARD_RADIUS.dp)

/** Letak sampul 48 dp di [MupaTrackRow]: jarak tepi 4 dan 7 dp. */
private val ROW_ART_START = 28.dp
private val ROW_ART_CENTRE = 31.dp
