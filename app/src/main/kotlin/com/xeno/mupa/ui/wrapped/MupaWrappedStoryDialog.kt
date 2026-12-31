package com.xeno.mupa.ui.wrapped

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.genre.localizedLabel
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.launch
import java.io.File
import java.text.NumberFormat
import java.time.format.TextStyle as DateTextStyle
import java.util.Calendar
import kotlin.math.roundToInt

internal val EditorialEase = CubicBezierEasing(0.18f, 0f, 0f, 1f)

/** [seconds] di layar dan di video. Bagian terakhir berhenti di layar sampai disentuh. */
internal enum class WrappedBeat(val scene: CoverScene, val seconds: Float) {
    OPENING(CoverScene.TUNNEL, 3.5f),
    MINUTES(CoverScene.WALL, 3.5f),
    ARTIST(CoverScene.HELIX, 4f),
    SONG(CoverScene.ORBIT, 4.5f),
    TOP_FIVE(CoverScene.FIVE, 5f),
    TASTE(CoverScene.GLOBE, 4f),
    FINALE(CoverScene.HEART, 3.5f),
}

/** Perpindahan ke bagian [beat], sama untuk layar dan video. */
internal fun MemoryCoverField.enter(beat: WrappedBeat) {
    when (val next = beat.scene) {
        CoverScene.TUNNEL -> {
            go(next, 0.25f)
            rush()
        }
        CoverScene.HELIX, CoverScene.GLOBE -> go(next, 0.45f, byIndex = true)
        else -> go(next, 0.35f)
    }
}

/** Di pembuka, sampul yang baru menyebar langsung berkumpul menjadi angka tahun. */
internal fun MemoryCoverField.follow(beat: WrappedBeat, beatSeconds: Float) {
    if (beat == WrappedBeat.OPENING && scene == CoverScene.TUNNEL && beatSeconds >= YEAR_AT) go(CoverScene.YEAR, 0.5f, byIndex = true)
}

private const val YEAR_AT = 0.9f

/** Lagu teratas dan lagu harian yang mengisi layar; lima besar selalu ikut. */
internal fun wrappedCovers(stats: ListeningStatsSnapshot): List<MemoryCover> {
    val plays = LinkedHashMap<String, Pair<Track, Int>>()
    stats.days.forEach { day ->
        day.tracks.forEach { plays[it.track.id] = it.track to (plays[it.track.id]?.second ?: 0) + it.playCount }
    }
    val daily = plays.values.sortedByDescending { it.second }.map { it.first }
    return (stats.topTracks.map { it.track } + daily + stats.recentlyPlayed)
        .distinctBy { it.id }
        .take(MAX_COVERS)
        .map(::MemoryCover)
}

internal fun MemoryCoverField.fillFrom(covers: List<MemoryCover>, stats: ListeningStatsSnapshot) {
    this.covers.fill(null)
    featured.fill(false)
    if (covers.isEmpty()) return
    val artist = stats.topArtists.firstOrNull()?.artistName?.lowercase()
    val artistCovers = covers.filter { artist != null && it.track.artistName.trim().lowercase() == artist }
    for (i in 0 until MemoryCoverField.COUNT) {
        this.covers[i] = covers[i % covers.size]
        if (i % 5 == 1 && artistCovers.isNotEmpty()) {
            this.covers[i] = artistCovers[i / 5 % artistCovers.size]
            featured[i] = true
        }
    }
    stats.topTracks.take(5).forEachIndexed { rank, top ->
        this.covers[MemoryCoverField.HERO + rank] = covers.firstOrNull { it.track.id == top.track.id }
        featured[MemoryCoverField.HERO + rank] = false
    }
}

private const val MAX_COVERS = 40

/**
 * Kilas Balik: sampul lagu menyebar ke seluruh layar, lalu berubah bentuk di tiap bagian.
 * Lagu teratas diputar sebagai pengiring. Ketuk kanan/kiri untuk pindah, tahan untuk jeda, geser untuk memutar.
 */
@Composable
fun MupaWrappedStoryDialog(
    stats: ListeningStatsSnapshot,
    displayName: String,
    avatarFile: File?,
    initials: String,
    onPlayTrack: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalMupaHaptics.current
    val scope = rememberCoroutineScope()
    // Dikunci saat dibuka: lagu pengiring ikut tercatat dan tidak boleh mengubah cerita di tengah jalan.
    val shown = remember { stats }
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val field = rememberMemoryCoverField()
    val covers = remember { wrappedCovers(shown) }
    val beats = WrappedBeat.entries

    var beatIndex by remember { mutableIntStateOf(0) }
    var isHeld by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var sinceAutoAdvance by remember { mutableFloatStateOf(1f) }
    var isSharing by remember { mutableStateOf(false) }
    // -1 = tidak sedang membuat video.
    var videoProgress by remember { mutableFloatStateOf(-1f) }
    var video by remember { mutableStateOf<File?>(null) }
    val texts = remember { WrappedTexts(shown, displayName) }

    val soundtrack = remember { shown.topTracks.firstOrNull()?.track ?: shown.recentlyPlayed.firstOrNull() }
    LaunchedEffect(Unit) {
        soundtrack?.let(onPlayTrack)
        field.setYear(year)
        field.fillFrom(covers, shown)
        launch { covers.loadAll(context) }
        launch { field.covers[MemoryCoverField.HERO]?.loadHero(context) }
    }

    fun show(index: Int) {
        val next = index.coerceIn(0, beats.lastIndex)
        progress = 0f
        beatIndex = next
        field.enter(beats[next])
    }

    MemoryStage(
        field = field,
        tag = "wrapped_story_root",
        onDismiss = onDismiss,
        onHold = { isHeld = it },
        onTap = { forward ->
            // Ketukan yang datang tepat setelah pindah otomatis ditujukan untuk bagian sebelumnya.
            val isLate = forward && sinceAutoAdvance < 0.25f
            when {
                isLate || (forward && beatIndex == beats.lastIndex) -> Unit
                !forward && beatIndex == 0 -> progress = 0f
                else -> {
                    haptics.tick()
                    show(beatIndex + if (forward) 1 else -1)
                }
            }
        },
        onFrame = { seconds ->
            if (field.width > 0f && !field.isOpened) field.burstOpen()
            sinceAutoAdvance += seconds
            val length = beats[beatIndex].seconds
            if (!isHeld) {
                progress += seconds / length
                field.follow(beats[beatIndex], progress * length)
                if (progress >= 1f && beatIndex < beats.lastIndex) {
                    show(beatIndex + 1)
                    sinceAutoAdvance = 0f
                }
            }
        },
    ) {
        AnimatedContent(
            targetState = beats[beatIndex],
            transitionSpec = {
                fadeIn(tween(360, delayMillis = 90)) togetherWith fadeOut(tween(140)) using null
            },
            contentAlignment = Alignment.Center,
            label = "wrappedBeat",
            modifier = Modifier.fillMaxSize(),
        ) { beat ->
            when (beat) {
                WrappedBeat.OPENING -> OpeningBeat(texts, avatarFile, initials)
                WrappedBeat.MINUTES -> MinutesBeat(shown, texts)
                WrappedBeat.ARTIST -> ArtistBeat(shown, texts)
                WrappedBeat.SONG -> SongBeat(shown, texts) {
                    haptics.confirm()
                    onPlayTrack(it)
                }
                WrappedBeat.TOP_FIVE -> TopFiveBeat(shown, texts) {
                    haptics.confirm()
                    onPlayTrack(it)
                }
                WrappedBeat.TASTE -> TasteBeat(shown, texts)
                WrappedBeat.FINALE -> FinaleBeat(
                    texts = texts,
                    isSharing = isSharing,
                    videoProgress = videoProgress,
                    onShareVideo = {
                        if (videoProgress < 0f) {
                            haptics.confirm()
                            videoProgress = 0f
                            scope.launch {
                                val ready = video?.takeIf { it.exists() }
                                val song = if (ready == null) soundtrack?.let { soundtrackFor(context, it, WrappedVideoFrames.SECONDS, FPS) } else null
                                if (ready == null && soundtrack != null && song == null) {
                                    videoProgress = -1f
                                    Toast.makeText(
                                        context,
                                        mupaText("Lagunya belum bisa diambil. Cek internetmu, lalu coba lagi.", "Couldn't get the song. Check your internet and try again.", "无法获取歌曲。请检查网络后重试。"),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    return@launch
                                }
                                val file = ready ?: renderWrappedVideo(
                                    context, shown, covers, year, displayName, initials, avatarFile, song,
                                ) { videoProgress = it.coerceAtLeast(0.01f) }
                                video = file
                                if (ready == null && file != null && saveVideoToGallery(context, file) != null) {
                                    Toast.makeText(context, mupaText("Video tersimpan di galeri", "Video saved to gallery", "视频已保存到相册"), Toast.LENGTH_SHORT).show()
                                }
                                videoProgress = -1f
                                if (file == null || !shareStoryFile(context, file, "video/mp4")) {
                                    Toast.makeText(context, mupaText("Gagal membuat video", "Couldn't make the video", "无法生成视频"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    onPlayTop = shown.topTracks.firstOrNull()?.track?.let { top ->
                        {
                            haptics.confirm()
                            onPlayTrack(top)
                        }
                    },
                    onReplay = {
                        haptics.tick()
                        show(0)
                    },
                    onShare = {
                        if (!isSharing) {
                            isSharing = true
                            scope.launch {
                                val ok = shareWrappedPoster(context, shown, field, year)
                                isSharing = false
                                if (!ok) {
                                    Toast.makeText(context, mupaText("Gagal menyiapkan poster", "Couldn't prepare the poster", "无法生成海报"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                )
            }
        }

        StoryBar(
            count = beats.size,
            current = beatIndex,
            progress = { if (beatIndex == beats.lastIndex) 1f else progress.coerceIn(0f, 1f) },
            onSkip = if (beatIndex < beats.lastIndex) ({ show(beats.lastIndex) }) else null,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun StoryBar(count: Int, current: Int, progress: () -> Float, onSkip: (() -> Unit)?, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(count) { i ->
            val fill = { if (i < current) 1f else if (i == current) progress() else 0f }
            Box(
                Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .testTag("wrapped_beat_progress_$i")
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fill(), 0f..1f) }
                    .drawBehind {
                        drawRect(Color.White.copy(alpha = 0.28f))
                        drawRect(MemoryInk, size = Size(size.width * fill(), size.height))
                    },
            )
        }
        if (onSkip != null) {
            Box(
                Modifier.heightIn(min = 48.dp).clip(MupaRadii.Pill).clickable(onClick = onSkip).padding(start = 10.dp, end = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(mupaTr("Lewati", "Skip", "跳过"), style = MemoryBody.copy(fontSize = 15.sp))
            }
        }
        MemoryCloseButton(onDismiss)
    }
}

@Composable
internal fun CenterText(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
internal fun BottomText(title: String, body: String? = null, extra: @Composable () -> Unit = {}) = BottomStack {
    RisingTitle(title)
    if (body != null) Text(body, style = MemoryBody, modifier = Modifier.widthIn(max = 340.dp))
    extra()
}

@Composable
private fun BottomStack(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** Angka besar yang menghitung naik. */
@Composable
internal fun CountingNumber(value: Int) {
    val count = remember(value) { Animatable(0f) }
    LaunchedEffect(value) { count.animateTo(1f, tween(1_300, delayMillis = 250, easing = CubicBezierEasing(0.1f, 0.8f, 0.2f, 1f))) }
    val format = NumberFormat.getIntegerInstance(memoryLocale())
    val finalText = format.format(value)
    Text(
        text = format.format((value * count.value).roundToInt()),
        style = MemoryTitle.copy(
            fontSize = if (finalText.length > 6) 72.sp else 92.sp,
            lineHeight = 94.sp,
            letterSpacing = (-4).sp,
            fontFeatureSettings = TABULAR_NUMS_FEATURE,
        ),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun OpeningBeat(texts: WrappedTexts, avatarFile: File?, initials: String) {
    val context = LocalContext.current
    BottomStack {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MupaPalette.Surface2), contentAlignment = Alignment.Center) {
            if (avatarFile != null) {
                AsyncImage(
                    model = remember(avatarFile) { ImageRequest.Builder(context).data(avatarFile).size(256).build() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(initials, style = MemoryBody.copy(fontSize = 22.sp, fontWeight = FontWeight.Black))
            }
        }
        RisingTitle(texts.hello)
        Text(texts.openingBody, style = MemoryBody)
    }
}

@Composable
private fun MinutesBeat(stats: ListeningStatsSnapshot, texts: WrappedTexts) = CenterText {
    Text(texts.minutesIntro, style = MemoryBody)
    CountingNumber(stats.totalMinutes)
    Text(texts.minutesBody, style = MemoryBody, modifier = Modifier.widthIn(max = 320.dp))
}

@Composable
internal fun RhythmBeat(texts: WrappedTexts, field: MemoryCoverField) {
    var selected by remember { mutableIntStateOf(texts.peakDay) }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 68.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(texts.rhythmTitle(selected), style = MemoryTitle)
            texts.rhythmBody(selected)?.let { Text(it, style = MemoryBody) }
        }
        val step = with(LocalDensity.current) { field.barStep().toDp() }
        val base = with(LocalDensity.current) { field.barBase().toDp() }
        Row(Modifier.align(Alignment.TopCenter).offset(y = base)) {
            repeat(7) { i ->
                Box(Modifier.width(step).height(48.dp).clip(MupaRadii.Pill).clickable { selected = i }, contentAlignment = Alignment.Center) {
                    Text(
                        text = texts.dayName(i, DateTextStyle.SHORT),
                        style = MemoryBody.copy(fontSize = 14.sp, fontWeight = if (i == selected) FontWeight.ExtraBold else FontWeight.Medium),
                        color = if (i == selected) MemoryInk else MemoryMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistBeat(stats: ListeningStatsSnapshot, texts: WrappedTexts) {
    BottomText(texts.artistTitle, texts.artistBody) {
        Column(Modifier.widthIn(max = 380.dp).padding(top = 6.dp)) {
            stats.topArtists.drop(1).take(4).forEach { artist ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(artist.artistName, style = MemoryBody.copy(textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(texts.plays(artist.playCount), style = MemoryBody.copy(fontSize = 14.sp), color = MemoryMuted)
                }
            }
        }
    }
}

@Composable
internal fun playsLabel(count: String): String = mupaTr("$count kali", "$count plays", "$count 次")

@Composable
private fun SongBeat(stats: ListeningStatsSnapshot, texts: WrappedTexts, onPlay: (Track) -> Unit) {
    val top = stats.topTracks.firstOrNull() ?: return BottomText(texts.songTitle)
    BottomText(texts.songTitle, texts.songBody) {
        MemoryButton(mupaTr("Putar dari awal", "Play from the start", "从头播放"), onClick = { onPlay(top.track) }, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun TopFiveBeat(stats: ListeningStatsSnapshot, texts: WrappedTexts, onPlay: (Track) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val span = minOf(maxWidth, 480.dp)
        val left = (maxWidth - span) / 2 + span * 0.4f
        RisingTitle(
            texts.fiveTitle,
            style = MemoryTitle.copy(fontSize = 30.sp, lineHeight = 34.sp),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 60.dp),
        )
        stats.topTracks.take(5).forEachIndexed { rank, item ->
            Column(
                modifier = Modifier
                    .offset(x = left - 10.dp, y = maxHeight * MemoryCoverField.fiveRowCenter(rank) - 32.dp)
                    .widthIn(max = span * 0.6f)
                    .height(64.dp)
                    .clip(MupaRadii.Card)
                    .clickable { onPlay(item.track) }
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(item.track.title, style = MemoryBody.copy(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.track.artistName}, ${texts.plays(item.playCount)}",
                    style = MemoryBody.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Start),
                    color = MemoryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        texts.record?.let { record ->
            Text(
                text = record,
                style = MemoryBody.copy(fontSize = 15.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp),
            )
        }
    }
}

@Composable
private fun TasteBeat(stats: ListeningStatsSnapshot, texts: WrappedTexts) {
    val taste = stats.tasteProfile
    val top = taste.topGenres.firstOrNull()?.takeIf { texts.showsGenres }
        ?: return BottomText(texts.tasteTitle, texts.tasteBody)
    BottomText(texts.genreHeading ?: texts.tasteTitle, texts.tasteTitle.takeIf { texts.genreHeading != null }) {
        Column(Modifier.widthIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            taste.topGenres.take(4).forEach { genre ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(genre.scene.localizedLabel, style = MemoryBody.copy(fontSize = 15.sp, lineHeight = 19.sp, textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.weight(1f).height(9.dp).clip(CircleShape).drawBehind {
                            drawRect(Color.White.copy(alpha = 0.16f))
                            drawRect(MupaPalette.LogoCoral, size = Size(size.width * genre.percentage / top.percentage.coerceAtLeast(1), size.height))
                        },
                    )
                    Text("${genre.percentage}%", style = MemoryBody.copy(fontSize = 14.sp, textAlign = TextAlign.End), color = MemoryMuted, modifier = Modifier.width(40.dp))
                }
            }
            Text(
                texts.tasteMood,
                style = MemoryBody.copy(fontSize = 14.sp),
                color = MemoryMuted,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun HoursBeat(texts: WrappedTexts, field: MemoryCoverField) {
    Box(Modifier.fillMaxSize()) {
        val center = with(LocalDensity.current) { field.clockCenter().toDp() }
        Column(
            Modifier.align(Alignment.TopCenter).offset(y = center - 36.dp).height(72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(texts.peakHour, style = MemoryTitle.copy(fontSize = 30.sp, lineHeight = 34.sp))
            Text(texts.peakHourLabel, style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 17.sp), color = MemoryMuted)
        }
        BottomText(texts.hoursTitle)
    }
}

@Composable
private fun FinaleBeat(
    texts: WrappedTexts,
    isSharing: Boolean,
    videoProgress: Float,
    onShareVideo: () -> Unit,
    onPlayTop: (() -> Unit)?,
    onReplay: () -> Unit,
    onShare: () -> Unit,
) {
    BottomText(texts.persona) {
        Row(Modifier.widthIn(max = 420.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            texts.figures.forEach { (value, label) -> FinaleFigure(value, label, Modifier.weight(1f)) }
        }
        val percent = (videoProgress * 100).roundToInt()
        MemoryButton(
            if (videoProgress < 0f) {
                mupaTr("Bagikan video", "Share video", "分享视频")
            } else {
                if (percent == 0) {
                    mupaTr("Menyiapkan lagu...", "Preparing the song...", "正在准备歌曲...")
                } else mupaTr("Membuat video $percent%", "Making video $percent%", "生成视频 $percent%")
            },
            onShareVideo, Modifier.widthIn(max = 420.dp).fillMaxWidth(), primary = true,
        )
        Row(Modifier.widthIn(max = 420.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MemoryButton(
                if (isSharing) mupaTr("Menyiapkan...", "Preparing...", "生成中...") else mupaTr("Poster", "Poster", "海报"),
                onShare, Modifier.weight(1f),
            )
            if (onPlayTop != null) MemoryButton(mupaTr("Putar top 5", "Play top 5", "播放前五"), onPlayTop, Modifier.weight(1f))
            MemoryButton(mupaTr("Ulangi", "Replay", "重看"), onReplay, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FinaleFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MemoryTitle.copy(fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.5).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium), color = MemoryMuted, maxLines = 1)
    }
}
