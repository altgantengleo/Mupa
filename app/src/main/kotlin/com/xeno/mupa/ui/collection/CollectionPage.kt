package com.xeno.mupa.ui.collection

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaCollageCover
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.DownloadStatus
import com.xeno.mupa.navigation.LocalIsPlayerOpen
import com.xeno.mupa.navigation.LocalTopStripCover
import com.xeno.mupa.ui.mix.TravelState
import com.xeno.mupa.ui.mix.travelLabel
import com.xeno.mupa.ui.mix.travelState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Isi satu halaman: playlist sendiri, playlist pintar, album tersimpan, atau album dari lagu yang tersimpan. */
internal data class CollectionContent(
    val id: String,
    val title: String,
    /** Siapa atau apa, misalnya nama artis album. Kosong untuk playlist sendiri. */
    val about: String = "",
    /** Jenis koleksi yang perlu disebut, misalnya "Playlist Pintar". */
    val kind: String = "",
    val ownCover: String? = null,
    val tracks: List<Track>,
    val emptyText: String = "",
) {
    val pictures: List<String> = coverPictures(ownCover, tracks.map { it.artworkUrl })
}

internal class CollectionMenuItem(val icon: ImageVector, val label: String, val isDanger: Boolean = false, val onClick: () -> Unit)

/** Yang bisa dilakukan dari halaman koleksi. Yang `null` tidak ditawarkan. */
internal class CollectionActions(
    val onPlay: (List<Track>, Int) -> Unit,
    val onShuffle: (List<Track>) -> Unit,
    val onDownload: (List<Track>) -> Unit,
    val onMore: (Track) -> Unit,
    val onPlayNext: (Track) -> Unit,
    val onAddToQueue: (Track) -> Unit,
    val onAddSongs: (() -> Unit)? = null,
    val onEditRules: (() -> Unit)? = null,
    val onMoveTrack: ((Int, Int) -> Unit)? = null,
    val menu: List<CollectionMenuItem> = emptyList(),
)

/** Waktu untuk memuat koleksi yang belum ada di Pustaka sebelum halamannya ditutup lagi. */
private const val LOAD_MS = 3_000L

/** Halaman koleksi di atas Pustaka. */
@Composable
internal fun CollectionPage(
    page: CollectionPageState,
    content: CollectionContent?,
    actions: CollectionActions?,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    playingTrackId: String?,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    isReordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Koleksi yang baru dihapus tetap digambar sampai halamannya selesai menutup.
    var last by remember { mutableStateOf<Pair<CollectionContent, CollectionActions>?>(null) }
    if (content != null && actions != null && content.id == page.shownId) last = content to actions
    LaunchedEffect(content == null, page.isOpen) {
        if (!page.isOpen || content != null) return@LaunchedEffect
        // Koleksinya hilang dari Pustaka. Yang baru dipulihkan atau baru diimpor diberi waktu untuk dimuat.
        if (last?.first?.id != page.shownId) delay(LOAD_MS)
        page.close(canFly = false)
    }
    val strip = LocalTopStripCover.current
    DisposableEffect(strip, page) {
        val cover = { page.backdropAlpha }
        strip?.value = cover
        onDispose { if (strip?.value === cover) strip.value = null }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { page.root = it }) {
        val (shown, does) = last?.takeIf { it.first.id == page.shownId } ?: return@Box
        key(shown.id) {
            OpenPage(page, shown, does, offlineTrackIds, downloads, playingTrackId, stripArtistName, contentPadding, isReordering, onReorderingChange)
        }
    }
}

@Composable
private fun OpenPage(
    page: CollectionPageState,
    shown: CollectionContent,
    actions: CollectionActions,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    playingTrackId: String?,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    isReordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
) {
    val list = rememberLazyListState()
    val density = LocalDensity.current
    var size by remember { mutableStateOf(Size.Zero) }
    val hero = Size(size.width, minOf(size.width * 0.98f, size.height * 0.52f))
    val cover = shown.pictures.firstOrNull()
    val tint by animateColorAsState(rememberCoverTint(cover), tween(260), label = "pageTint")
    val base = MaterialTheme.colorScheme.background
    val scroll = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else hero.height * 2f }
    // 0 = sampul masih besar, 1 = judul sudah pindah ke bilah atas.
    val folded = { ((scroll() - hero.height * 0.62f) / (hero.height * 0.22f).coerceAtLeast(1f)).coerceIn(0f, 1f) }
    val coverInView = { scroll() < hero.height * 0.6f }

    val isPlayerOpen = LocalIsPlayerOpen.current
    PredictiveBackHandler(enabled = page.isOpen && !isPlayerOpen()) { events ->
        try {
            events.collect { page.lean(it.progress, coverInView()) }
            if (isReordering) {
                onReorderingChange(false)
                page.straighten()
            } else {
                page.close(coverInView())
            }
        } catch (cancelled: CancellationException) {
            page.straighten()
            throw cancelled
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .testTag("collection_page")
            // Sentuhan tidak tembus ke Pustaka di bawahnya.
            .pointerInput(Unit) {}
            .then(if (page.isOpen) Modifier else Modifier.clearAndSetSemantics {})
            .onGloballyPositioned { size = Size(it.size.width.toFloat(), it.size.height.toFloat()) }
            // Langsung ke layar dengan warna transparan: lapisan setengah transparan sebesar layar itu mahal.
            .drawBehind {
                drawRect(base, alpha = page.backdropAlpha)
                drawRect(Brush.verticalGradient(0f to tint, 0.52f to tint, 1f to base), alpha = page.backdropAlpha)
            },
    ) {
        if (size == Size.Zero) return@Box
        CollectionCover(page, shown.pictures, hero, { tint }, scroll)
        val headSpace = with(density) { hero.height.toDp() } - 74.dp
        PageList(page, shown, actions, list, headSpace, offlineTrackIds, downloads, playingTrackId, stripArtistName, contentPadding, isReordering, onReorderingChange)
        Box(
            Modifier
                .fillMaxWidth()
                .height(contentPadding.calculateTopPadding() + 92.dp)
                .drawBehind { drawRect(Brush.verticalGradient(0.68f to tint, 1f to tint.copy(alpha = 0f)), alpha = folded()) },
        )
        PageTopBar(
            shown = shown,
            actions = actions,
            folded = folded,
            shownAmount = { page.reveal(0) },
            onBack = { page.close(coverInView()) },
            modifier = Modifier.padding(top = contentPadding.calculateTopPadding()),
        )
    }
}

@Composable
private fun PageList(
    page: CollectionPageState,
    shown: CollectionContent,
    actions: CollectionActions,
    list: LazyListState,
    headSpace: Dp,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    playingTrackId: String?,
    stripArtistName: Boolean,
    contentPadding: PaddingValues,
    isReordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
) {
    val tracks = shown.tracks
    val rows = (page.readyItems - 1).coerceIn(0, tracks.size)
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        modifier = Modifier.fillMaxSize().testTag("collection_list"),
    ) {
        if (page.readyItems > 0) {
            item(key = "head") {
                Column(Modifier.padding(top = headSpace, start = MupaSpacing.ScreenHorizontal, end = MupaSpacing.ScreenHorizontal).rises(page, 0)) {
                    PageHead(shown, actions, offlineTrackIds, downloads, isReordering, onReorderingChange)
                }
            }
        }
        if (page.readyItems > 1 && tracks.isEmpty()) {
            item(key = "empty") {
                MupaEmptyState(
                    icon = Icons.Rounded.Add,
                    title = mupaTr("Belum ada lagu", "No songs yet", "还没有歌曲"),
                    subtitle = shown.emptyText,
                    actionLabel = if (actions.onAddSongs != null) mupaTr("Tambah Lagu", "Add Songs", "添加歌曲") else null,
                    onAction = actions.onAddSongs,
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal).rises(page, 1),
                )
            }
        }
        itemsIndexed(if (rows == tracks.size) tracks else tracks.subList(0, rows), key = { i, track -> "${i}_${track.id}" }, contentType = { _, _ -> "track" }) { i, track ->
            val display = remember(track, stripArtistName) { TrackDisplayRules.formatTrack(track, stripArtistName) }
            Row(Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal).rises(page, i + 1), verticalAlignment = Alignment.CenterVertically) {
                MupaTrackRow(
                    title = display.title,
                    subtitle = display.subtitle,
                    durationText = display.durationText.takeIf { track.durationMs > 0L },
                    artworkUrl = track.artworkUrl ?: shown.ownCover,
                    isPlaying = track.id == playingTrackId,
                    onClick = { actions.onPlay(tracks, i) },
                    onMoreClick = { actions.onMore(track) }.takeIf { !isReordering },
                    onSwipePlayNext = { actions.onPlayNext(track) }.takeIf { !isReordering },
                    onSwipeAddToQueue = { actions.onAddToQueue(track) }.takeIf { !isReordering },
                    showHairlineDivider = i < tracks.lastIndex,
                    modifier = Modifier.weight(1f),
                )
                if (isReordering) actions.onMoveTrack?.let { move -> MoveButtons(i, tracks.lastIndex, move) }
            }
        }
    }
}

@Composable
private fun MoveButtons(index: Int, last: Int, onMove: (Int, Int) -> Unit) {
    IconButton(onClick = { onMove(index, index - 1) }, enabled = index > 0, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Rounded.ArrowUpward, mupaTr("Naikkan", "Move up", "上移"), Modifier.size(19.dp))
    }
    IconButton(onClick = { onMove(index, index + 1) }, enabled = index < last, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Rounded.ArrowDownward, mupaTr("Turunkan", "Move down", "下移"), Modifier.size(19.dp))
    }
}

/** Naik dari bawah bergantian selama halaman terbuka. */
private fun Modifier.rises(page: CollectionPageState, order: Int) = graphicsLayer {
    val shown = page.reveal(order)
    compositingStrategy = if (page.isMoving) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
    alpha = shown
    translationY = if (page.isOpen) (1f - shown) * 34.dp.toPx() else 0f
}

@Composable
private fun PageHead(
    shown: CollectionContent,
    actions: CollectionActions,
    offlineTrackIds: Set<String>,
    downloads: Map<String, DownloadStatus>,
    isReordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
) {
    val tracks = shown.tracks
    val missing = remember(tracks, offlineTrackIds) { tracks.filter { it.sourceType == AudioSourceType.STREAMING && it.id !in offlineTrackIds } }
    Text(
        text = shown.title,
        style = MaterialTheme.typography.headlineLarge.copy(
            fontSize = 34.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.03).em,
            lineBreak = LineBreak.Heading,
            shadow = Shadow(Color.Black.copy(alpha = 0.28f), Offset(0f, 2f), 36f),
        ),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    Column(Modifier.padding(top = 6.dp)) {
        val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp)
        if (shown.about.isNotBlank()) Text(shown.about, style = style.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onBackground)
        if (tracks.isNotEmpty()) Text(collectionSummary(tracks, shown.kind), style = style, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f))
    }
    Row(Modifier.padding(top = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (isReordering) {
            MupaAppleActionButton(
                text = mupaTr("Selesai mengatur urutan", "Done reordering", "完成排序"),
                icon = Icons.Rounded.Check,
                filledPrimary = true,
                onClick = { onReorderingChange(false) },
                modifier = Modifier.weight(1f),
            )
        } else if (tracks.isNotEmpty()) {
            MupaAppleActionButton(
                text = mupaTr("Putar", "Play", "播放"),
                icon = Icons.Rounded.PlayArrow,
                filledPrimary = true,
                onClick = { actions.onPlay(tracks, 0) },
                modifier = Modifier.weight(1f),
            )
            MupaAppleActionButton(
                text = mupaTr("Acak", "Shuffle", "随机"),
                icon = Icons.Rounded.Shuffle,
                onClick = { actions.onShuffle(tracks) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (!isReordering && tracks.any { it.sourceType == AudioSourceType.STREAMING }) {
        Box(Modifier.padding(bottom = 10.dp)) {
            TravelPill(tracks.size, missing, downloads) { actions.onDownload(missing.filter { it.id !in downloads }) }
        }
    }
}

/** Cincinnya terisi sebanyak lagu yang sudah ada di HP. Tulisannya sama dengan di halaman mix, termasuk perkiraan ukurannya. */
@Composable
private fun TravelPill(total: Int, missing: List<Track>, downloads: Map<String, DownloadStatus>, onDownload: () -> Unit) {
    val ready = total - missing.size
    val state = remember(missing, downloads) { travelState(missing, downloads) }
    val filled by animateFloatAsState(ready / total.toFloat(), tween(500), label = "ready")
    val color = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .then(
                if (state is TravelState.Missing) {
                    Modifier.background(color.copy(alpha = 0.1f)).clickable(role = Role.Button, onClick = onDownload).padding(start = 11.dp, end = 16.dp)
                } else {
                    Modifier
                },
            )
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier.size(24.dp).drawBehind {
                val stroke = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
                // Garisnya di dalam kotak: animateContentSize memotong apa pun yang keluar.
                val edge = Offset(stroke.width / 2, stroke.width / 2)
                val ring = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(color, 0f, 360f, false, edge, ring, alpha = 0.22f, style = stroke)
                drawArc(accent, -90f, 360f * filled, false, edge, ring, style = stroke)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (missing.isEmpty()) Icons.Rounded.Check else Icons.Rounded.ArrowDownward, null, Modifier.size(14.dp), tint = color)
        }
        Text(travelLabel(state, ready, total), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

@Composable
private fun PageTopBar(
    shown: CollectionContent,
    actions: CollectionActions,
    folded: () -> Float,
    shownAmount: () -> Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = MupaSpacing.ScreenHorizontal)
            .graphicsLayer { alpha = shownAmount() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OverCover(Icons.AutoMirrored.Rounded.ArrowBack, mupaTr("Kembali", "Back", "返回"), onBack)
        Row(
            Modifier
                .weight(1f)
                .clearAndSetSemantics {}
                .graphicsLayer {
                    alpha = folded()
                    translationY = (1f - folded()) * 10.dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shape = RoundedCornerShape(9.dp)
            if (shown.pictures.size > 1) MupaCollageCover(shown.pictures, 32.dp, shape = shape) else MupaArtworkBox(shown.pictures.firstOrNull(), null, 32.dp, shape)
            Text(shown.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Satu tempat, dua tugas: tambah lagu selama sampulnya besar, putar sesudah judulnya pindah ke sini.
        SwapButton(folded, actions.onAddSongs, onPlay = { actions.onPlay(shown.tracks, 0) }.takeIf { shown.tracks.isNotEmpty() })
        actions.onEditRules?.let { OverCover(Icons.Rounded.Edit, mupaTr("Ubah syarat", "Edit rules", "编辑条件"), it) }
        if (actions.menu.isNotEmpty()) OverCover(Icons.Rounded.MoreHoriz, mupaTr("Pilihan", "Options", "选项"), { isMenuOpen = true })
    }
    if (isMenuOpen) CollectionMenuSheet(shown, actions.menu) { isMenuOpen = false }
}

@Composable
private fun SwapButton(folded: () -> Float, onAdd: (() -> Unit)?, onPlay: (() -> Unit)?) {
    val showsPlay by remember(onPlay != null) { derivedStateOf { onPlay != null && folded() > 0.5f } }
    val amount by animateFloatAsState(if (showsPlay) 1f else 0f, tween(200), label = "swap")
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        if (onAdd != null && amount < 1f) {
            OverCover(Icons.Rounded.Add, mupaTr("Tambah lagu", "Add songs", "添加歌曲"), onAdd, Modifier.graphicsLayer { alpha = 1f - amount })
        }
        if (onPlay != null && amount > 0f) {
            Box(
                Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        alpha = amount
                        scaleX = 0.6f + 0.4f * amount
                        scaleY = scaleX
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button, onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, mupaTr("Putar", "Play", "播放"), Modifier.size(23.dp), tint = MupaPalette.LogoCharcoal)
            }
        }
    }
}

/** Tombol bulat yang tetap terbaca di atas sampul seterang apa pun. */
@Composable
private fun OverCover(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    MupaGlassIconButton(icon, label, onClick = onClick, modifier = modifier.background(Color(0x70121216), CircleShape), size = 40.dp, iconSize = 20.dp, onDarkOverlay = true)
}
