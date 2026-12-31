package com.xeno.mupa.ui.kita

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.kita.KitaSong
import com.xeno.mupa.data.kita.MixKita
import com.xeno.mupa.data.kita.SongOwner
import com.xeno.mupa.ui.kita.MixKitaMotion.Phase
import com.xeno.mupa.ui.mix.coverPaint
import com.xeno.mupa.ui.mix.mixArtRequest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt

/** Sampul yang ikut terbang: paling banyak delapan dari tiap orang, termasuk yang sama-sama disukai. */
internal fun kitaCovers(songs: List<KitaSong>): List<MixKitaMotion.Cover> {
    val out = ArrayList<MixKitaMotion.Cover>()
    val shared = songs.withIndex().filter { it.value.owner == SongOwner.BOTH }.take(MixKitaMotion.MAX_SHARED)
    for (isTheirs in listOf(false, true)) {
        shared.forEachIndexed { k, (row, _) -> out += MixKitaMotion.Cover(isTheirs, k, true, row, row) }
        val owner = if (isTheirs) SongOwner.THEIRS else SongOwner.MINE
        songs.withIndex().filter { it.value.owner == owner }.take(MixKitaMotion.GROUP - shared.size).forEachIndexed { k, (row, _) ->
            out += MixKitaMotion.Cover(isTheirs, shared.size + k, false, row, row)
        }
    }
    return out
}

@Composable
internal fun MixKitaStage(mix: MixKita, isNew: Boolean, playingTrackId: String?, contentPadding: PaddingValues, actions: MixKitaActions) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val animate = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    val motion = remember(mix) { MixKitaMotion(density.density) }
    val covers = remember(mix) { KitaCovers(mix.tracks, density.density) }
    val list = rememberLazyListState()
    var frame by remember { mutableLongStateOf(0L) }
    var isMoving by remember(mix) { mutableStateOf(isNew && animate) }
    var hasSize by remember { mutableStateOf(false) }
    var phase by remember(mix) { mutableStateOf(if (isNew && animate) Phase.APART else Phase.LIST) }
    val rowArtCentre = with(density) { 31.dp.toPx() }
    motion.rowX = with(density) { (MupaSpacing.ScreenHorizontal + 28.dp).toPx() }
    val bottom = with(density) { contentPadding.calculateBottomPadding().toPx() }

    /** @return seberapa jauh daftar bergeser. */
    fun readRows(): Float {
        val before = motion.rowY.copyOf()
        motion.rowY.fill(Float.NaN)
        val info = list.layoutInfo
        info.visibleItemsInfo.forEach { item ->
            val row = item.index - 1
            if (row in motion.rowY.indices) motion.rowY[row] = (item.offset - info.viewportStartOffset) + rowArtCentre
        }
        for (r in before.indices) if (!before[r].isNaN() && !motion.rowY[r].isNaN()) return motion.rowY[r] - before[r]
        return 0f
    }

    LaunchedEffect(mix) { covers.load(context) }
    LaunchedEffect(mix, hasSize) {
        if (!hasSize || motion.covers.isNotEmpty()) return@LaunchedEffect
        motion.start(kitaCovers(mix.songs), mix.percent, phase)
    }
    LaunchedEffect(isMoving, hasSize) {
        if (!isMoving || !hasSize) return@LaunchedEffect
        var before = 0L
        while (isMoving) {
            withFrameNanos { now ->
                val seconds = if (before == 0L) 0f else ((now - before) / 1e9f).coerceIn(0f, .034f)
                before = now
                covers.step(seconds)
                motion.followScroll(readRows())
                val moves = motion.step(seconds)
                if (phase != motion.phase) phase = motion.phase
                if (!moves) isMoving = false
                frame++
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .kitaGlow {
                frame
                if (isMoving) motion.glow else 1f
            }
            .onSizeChanged {
                motion.resize(it.width.toFloat(), it.height - bottom)
                hasSize = it.width > 0
            },
    ) {
        val merge = mupaTr("Satukan selera kalian", "Combine your tastes", "融合你们的口味")
        if (phase == Phase.LIST) {
            KitaList(mix, list, playingTrackId, contentPadding, actions, rowAlpha = {
                frame
                if (isMoving) motion.rowAlpha(it) else 1f
            }, onAgain = if (animate) {
                {
                    readRows()
                    motion.leaveList()
                    phase = Phase.APART
                    isMoving = true
                }
            } else {
                null
            })
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("mix_kita_stage")
                    .semantics {
                        contentDescription = merge
                        onClick {
                            motion.go(Phase.TOGETHER)
                            true
                        }
                    }
                    .pointerInput(motion) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (motion.phase != Phase.APART) return@awaitEachGesture
                            motion.hold(down.position.x, down.position.y)
                            var moved = 0f
                            drag(down.id) { change ->
                                val by = change.positionChange()
                                moved += by.getDistance()
                                motion.drag(by.x, by.y)
                                change.consume()
                            }
                            if (moved < viewConfiguration.touchSlop && motion.phase == Phase.APART) motion.go(Phase.TOGETHER) else motion.letGo()
                        }
                    },
            )
        }
        if (isMoving) {
            val placeholder = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    frame
                    covers.draw(drawContext.canvas.nativeCanvas, motion, placeholder)
                },
            )
            if (phase != Phase.LIST) {
                GroupName(mupaTr("Kamu", "You", "你"), MineColor, { frame }, motion, motion.mine, isAbove = true)
                GroupName(mix.friend, TheirsColor, { frame }, motion, motion.theirs, isAbove = false)
            }
            Number(motion) { frame }
        }
        if (phase == Phase.APART) {
            Text(
                text = mupaTr("Geser sampai menyatu, atau ketuk", "Drag them together, or tap", "拖到一起，或点一下"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).clearAndSetSemantics {}.padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            )
        }
        if (phase != Phase.LIST) {
            MupaGlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = mupaTr("Kembali", "Back", "返回"),
                onClick = actions.onBack,
                modifier = Modifier.padding(start = MupaSpacing.ScreenHorizontal, top = contentPadding.calculateTopPadding() + 8.dp),
            )
        }
    }
}

@Composable
private fun GroupName(name: String, color: Color, frame: () -> Long, motion: MixKitaMotion, group: MixKitaMotion.Group, isAbove: Boolean) {
    Text(
        text = name,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clearAndSetSemantics {}
            .graphicsLayer {
                frame()
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = if (motion.phase == Phase.APART && motion.age > .4f) (1f - motion.closeness() * 2.6f).coerceIn(0f, 1f) else 0f
                translationX = (group.x - size.width / 2).coerceIn(0f, (motion.width - size.width).coerceAtLeast(0f))
                translationY = group.y + motion.height * if (isAbove) -.245f else .215f
            }
            .background(MaterialTheme.colorScheme.background.copy(alpha = .84f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    )
}

@Composable
private fun Number(motion: MixKitaMotion, frame: () -> Long) {
    // Hanya angkanya yang disusun ulang, dan hanya saat berubah.
    val shown by remember(motion) {
        androidx.compose.runtime.derivedStateOf {
            frame()
            motion.percent.roundToInt()
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clearAndSetSemantics {}
            // Di tengah lingkaran sampul.
            .layout { measurable, constraints ->
                val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    text.place((constraints.maxWidth - text.width) / 2, (motion.height * .6f).roundToInt() - text.height / 2)
                }
            }
            .graphicsLayer {
                frame()
                // Tanpa lapisan terpisah: lebih murah, dan tulisannya tidak terpotong.
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = motion.numberAlpha.coerceIn(0f, 1f)
                scaleX = motion.numberScale
                scaleY = motion.numberScale
            },
    ) {
        Text(
            "$shown%",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 80.sp, lineHeight = 80.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = TABULAR_NUMS_FEATURE),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(mupaTr("cocok", "match", "契合"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun KitaList(
    mix: MixKita,
    list: androidx.compose.foundation.lazy.LazyListState,
    playingTrackId: String?,
    contentPadding: PaddingValues,
    actions: MixKitaActions,
    rowAlpha: (Int) -> Float,
    onAgain: (() -> Unit)?,
) {
    var isSaved by remember(mix) { mutableStateOf(false) }
    val title = mupaTr("Kamu & ${mix.friend}", "You & ${mix.friend}", "你和 ${mix.friend}")
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        modifier = Modifier.fillMaxSize().testTag("mix_kita_list"),
    ) {
        item(key = "kita_header") {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 14.dp).graphicsLayer { alpha = rowAlpha(0) },
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MupaGlassIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = mupaTr("Kembali", "Back", "返回"), onClick = actions.onBack)
                    MupaGlassIconButton(icon = Icons.Rounded.Delete, contentDescription = mupaTr("Hapus mix ini", "Delete this mix", "删除此混音"), onClick = { actions.onRemove(mix) })
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(kitaSummary(mix), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                    if (mix.sharedArtists.isNotEmpty()) {
                        val names = mix.sharedArtists.take(4).joinToString(", ")
                        Text(
                            mupaTr("Sama-sama suka $names", "You both like $names", "你们都喜欢 $names"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MupaAppleActionButton(
                        text = mupaTr("Putar", "Play", "播放"),
                        icon = Icons.Rounded.PlayArrow,
                        filledPrimary = true,
                        onClick = { actions.onPlay(mix.tracks, 0) },
                        modifier = Modifier.weight(1f),
                    )
                    MupaAppleActionButton(
                        text = mupaTr("Acak", "Shuffle", "随机"),
                        icon = Icons.Rounded.Shuffle,
                        onClick = { actions.onPlay(mix.tracks.shuffled(), 0) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MupaAppleTonalPill(
                        label = if (isSaved) mupaTr("Tersimpan", "Saved", "已保存") else mupaTr("Simpan", "Save", "保存"),
                        leadingIcon = if (isSaved) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                        selected = false,
                        onClick = {
                            if (!isSaved) actions.onSave(title, mix.tracks)
                            isSaved = true
                        },
                    )
                    if (onAgain != null) {
                        MupaAppleTonalPill(label = mupaTr("Satukan lagi", "Combine again", "再次融合"), selected = false, onClick = onAgain)
                    }
                }
            }
        }
        itemsIndexed(mix.songs, key = { _, song -> song.track.id }) { i, (track, owner) ->
            val who = when (owner) {
                SongOwner.BOTH -> mupaTr("Berdua", "Both", "共同")
                SongOwner.MINE -> mupaTr("Kamu", "You", "你")
                SongOwner.THEIRS -> mix.friend
            }
            MupaTrackRow(
                title = track.title,
                subtitle = "$who · ${track.artistName}",
                durationText = null,
                artworkUrl = track.artworkUrl,
                isPlaying = track.id == playingTrackId,
                onClick = { actions.onPlay(mix.tracks, i) },
                onSwipePlayNext = { actions.onPlayNext(track) },
                onSwipeAddToQueue = { actions.onAddToQueue(track) },
                modifier = Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = rowAlpha(i)
                },
            )
        }
    }
}

@Composable
internal fun kitaSummary(mix: MixKita): String {
    val n = mix.sharedSongs
    return when {
        n > 0 -> mupaTr("${mix.percent}% cocok, $n lagu sama-sama kalian suka", "${mix.percent}% match, $n songs you both love", "契合度 ${mix.percent}%，共同喜欢 $n 首歌")
        else -> mupaTr("${mix.percent}% cocok, ${mix.songs.size} lagu dari kalian berdua", "${mix.percent}% match, ${mix.songs.size} songs from both of you", "契合度 ${mix.percent}%，共 ${mix.songs.size} 首歌")
    }
}

/** Semua sampul dalam satu lapisan gambar, tanpa komponen per sampul. */
private class KitaCovers(private val tracks: List<Track>, private val density: Float) {
    private val side = MixKitaMotion.REST * density
    private val paints = arrayOfNulls<Paint>(tracks.size)
    private val shown = FloatArray(tracks.size)
    private val placeholder = Paint(Paint.ANTI_ALIAS_FLAG)

    suspend fun load(context: Context) = coroutineScope {
        val loader = SingletonImageLoader.get(context)
        tracks.take(MixKitaMotion.MAX_ROWS).forEachIndexed { i, track ->
            val url = track.artworkUrl?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            if (paints[i] == null) launch { loader.execute(mixArtRequest(context, url, isExtra = true)).image?.let { paints[i] = coverPaint(it.toBitmap(), side) } }
        }
    }

    fun step(seconds: Float) {
        for (i in shown.indices) if (paints[i] != null) shown[i] = min(1f, shown[i] + seconds * 7f)
    }

    fun draw(canvas: Canvas, motion: MixKitaMotion, placeholderArgb: Int) {
        val all = motion.covers
        // Yang sama-sama disukai paling depan, lalu urutan di kelompoknya.
        for (order in MixKitaMotion.GROUP - 1 downTo 0) for (n in all.indices) {
            val c = all[n]
            if (c.order == order) draw(canvas, c, placeholderArgb)
        }
    }

    private fun draw(canvas: Canvas, c: MixKitaMotion.Cover, placeholderArgb: Int) {
        val alpha = c.alpha.coerceIn(0f, 1f)
        if (alpha < .01f || c.scale <= 0f) return
        canvas.save()
        canvas.translate(c.x, c.y)
        canvas.scale(c.scale, c.scale)
        canvas.rotate(c.turn * DEGREES)
        canvas.translate(-side / 2, -side / 2)
        val radius = CORNER * density
        val paint = paints[c.track]
        if (paint == null || shown[c.track] < 1f) {
            placeholder.color = placeholderArgb
            placeholder.alpha = (alpha * 255).toInt()
            canvas.drawRoundRect(0f, 0f, side, side, radius, radius, placeholder)
        }
        if (paint != null) {
            paint.alpha = (alpha * shown[c.track] * 255).toInt()
            canvas.drawRoundRect(0f, 0f, side, side, radius, radius, paint)
        }
        canvas.restore()
    }

    private companion object {
        const val CORNER = 17f
        const val DEGREES = (180.0 / PI).toFloat()
    }
}
