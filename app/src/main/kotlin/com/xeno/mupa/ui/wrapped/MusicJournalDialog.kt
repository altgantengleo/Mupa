package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningDay
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.TrackListeningStat
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/** Satu bulan di jurnal. [days] berisi satu entri per tanggal, null bila tidak ada lagu. */
internal data class JournalMonth(
    val month: YearMonth,
    val days: List<ListeningDay?>,
    val plays: Int,
    val minutes: Int,
    val songCount: Int,
    val topSong: TrackListeningStat?,
    val topArtist: String?,
)

internal fun journalMonth(stats: ListeningStatsSnapshot, month: YearMonth): JournalMonth {
    val byDay = stats.days.associateBy { it.epochDay }
    val days = (1..month.lengthOfMonth()).map { byDay[month.atDay(it).toEpochDay().toInt()] }
    val songs = days.filterNotNull().flatMap { it.tracks }.groupBy { it.track.id }.values
        .map { same -> TrackListeningStat(same.last().track, same.sumOf { it.playCount }) }
        .sortedByDescending { it.playCount }
    // Bulan yang rinciannya sudah diringkas tetap punya jumlah yang benar.
    val total = stats.monthTotals[month.toString()]
    return JournalMonth(
        month = month,
        days = days,
        plays = total?.plays ?: days.sumOf { it?.plays ?: 0 },
        minutes = ((total?.seconds ?: days.sumOf { it?.seconds ?: 0L }) / 60).toInt(),
        songCount = songs.size,
        topSong = songs.firstOrNull(),
        topArtist = songs.filter { it.track.artistName.isNotBlank() }.groupBy { it.track.artistName.trim().lowercase() }.values
            .maxByOrNull { same -> same.sumOf { it.playCount } }?.first()?.track?.artistName?.trim(),
    )
}

/** Bulan pertama yang punya catatan; bulan ini bila belum ada. */
internal fun firstJournalMonth(stats: ListeningStatsSnapshot, today: YearMonth): YearMonth =
    minOf(
        stats.monthTotals.keys.minOrNull()?.let(YearMonth::parse) ?: today,
        stats.days.firstOrNull()?.let { YearMonth.from(LocalDate.ofEpochDay(it.epochDay.toLong())) } ?: today,
        today,
    )

private enum class JournalView(val scene: CoverScene, val seconds: Float) {
    OPENING(CoverScene.TUNNEL, 2.8f),
    SONGS(CoverScene.TUNNEL, 4.6f),
    MINUTES(CoverScene.WALL, 4.8f),
    TOP_SONG(CoverScene.ORBIT, 5.6f),
    RHYTHM(CoverScene.BARS, 6.2f),
    HOURS(CoverScene.CLOCK, 5f),
    CALENDAR(CoverScene.CALENDAR, 0f),
    DAY(CoverScene.DAY, 0f),
}

private val STORY = listOf(JournalView.SONGS, JournalView.MINUTES, JournalView.TOP_SONG, JournalView.RHYTHM, JournalView.HOURS)

/** Jurnal Musik: sampul menyebar satu layar penuh, lalu mendarat menjadi kalender bulan ini. */
@Composable
fun MusicJournalDialog(
    stats: ListeningStatsSnapshot,
    onPlay: (List<Track>) -> Unit,
    onDismiss: () -> Unit,
    /** Langsung membuka tanggal ini, bukan cerita bulan berjalan. */
    openAt: LocalDate? = null,
) {
    val context = LocalContext.current
    val haptics = LocalMupaHaptics.current
    val scope = rememberCoroutineScope()
    val locale = memoryLocale()
    val shown = remember { stats }
    val thisMonth = remember { YearMonth.now() }
    val firstMonth = remember { firstJournalMonth(shown, thisMonth) }
    val firstDay = remember { openAt?.takeIf { date -> shown.days.any { it.epochDay.toLong() == date.toEpochDay() } } }
    val texts = remember { WrappedTexts(shown, "") }
    val emptyField = rememberMemoryCoverField()
    val field = remember(emptyField) {
        emptyField.apply {
            setBars(shown.weekdayMinutes)
            setHours(shown.hourlyMinutes)
            if (firstDay != null) this.selectedDay = firstDay.dayOfMonth - 1
        }
    }
    val cache = remember { HashMap<String, MemoryCover>() }

    var month by remember { mutableStateOf(firstDay?.let(YearMonth::from) ?: thisMonth) }
    val data = remember(month) { journalMonth(shown, month) }
    var view by remember { mutableStateOf(if (firstDay != null) JournalView.DAY else JournalView.OPENING) }
    var selectedDay by remember { mutableIntStateOf((firstDay?.dayOfMonth ?: 1) - 1) }
    var isHeld by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isSharing by remember { mutableStateOf(false) }
    var pendingDeal by remember { mutableStateOf(false) }
    val covers = remember(data) { field.fillMonth(data, cache) }

    LaunchedEffect(data) { covers.loadAll(context) }
    LaunchedEffect(data, selectedDay, view) {
        val cover = when (view) {
            JournalView.DAY -> field.covers[selectedDay]
            JournalView.SONGS, JournalView.MINUTES, JournalView.TOP_SONG -> field.covers[MemoryCoverField.HERO]
            else -> null
        } ?: return@LaunchedEffect
        cover.load(context)
        cover.loadHero(context)
    }

    fun show(next: JournalView) {
        progress = 0f
        view = next
        when (next) {
            JournalView.OPENING, JournalView.SONGS -> {
                field.go(CoverScene.TUNNEL, 0.25f)
                field.rush()
            }
            JournalView.CALENDAR -> field.go(CoverScene.CALENDAR, 0.55f, byIndex = true)
            JournalView.DAY -> field.go(CoverScene.DAY, 0.08f)
            JournalView.RHYTHM, JournalView.HOURS -> field.go(next.scene, 0.6f, byIndex = true)
            else -> field.go(next.scene, 0.35f)
        }
    }

    fun nextInStory(step: Int = 1) {
        if (view == JournalView.OPENING) return show(JournalView.CALENDAR)
        val index = STORY.indexOf(view)
        if (index >= 0) show(STORY.getOrNull((index + step).coerceAtLeast(0)) ?: JournalView.CALENDAR)
    }

    MemoryStage(
        field = field,
        tag = "music_journal_root",
        onDismiss = onDismiss,
        onHold = { isHeld = it },
        onTap = { forward ->
            if (view.seconds > 0f) {
                haptics.tick()
                nextInStory(if (forward) 1 else -1)
            }
        },
        onFrame = { seconds ->
            if (field.width > 0f && !field.isOpened) {
                field.burstOpen()
                if (view == JournalView.DAY) field.go(CoverScene.DAY, 0.35f)
            }
            if (!isHeld && view.seconds > 0f) {
                progress += seconds / view.seconds
                if (progress >= 1f) nextInStory()
            }
        },
    ) {
        BackHandler(enabled = view == JournalView.DAY) { show(JournalView.CALENDAR) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val insets = WindowInsets.systemBars.asPaddingValues()
            val layout = remember(maxWidth, maxHeight, insets.calculateTopPadding(), insets.calculateBottomPadding(), month) {
                JournalLayout(maxWidth, maxHeight, insets.calculateTopPadding(), insets.calculateBottomPadding(), month)
            }
            val density = LocalDensity.current
            remember(layout, data, density) {
                with(density) { layout.applyTo(field, data) { it.toPx() } }
                if (pendingDeal) field.dealCalendar()
                pendingDeal = false
                layout
            }

            AnimatedContent(
                targetState = view,
                transitionSpec = { fadeIn(tween(360, delayMillis = 120)) togetherWith fadeOut(tween(140)) using null },
                label = "journalView",
                modifier = Modifier.fillMaxSize(),
            ) { current ->
                when (current) {
                    JournalView.OPENING -> CenterText { RisingTitle(monthTitle(month, locale), style = MemoryTitle.copy(fontSize = 46.sp, lineHeight = 50.sp)) }
                    JournalView.SONGS -> CenterText {
                        Text(month.month.getDisplayName(DateTextStyle.FULL_STANDALONE, locale), style = MemoryTitle)
                        CountingNumber(data.songCount)
                        Text(mupaTr("lagu yang berbeda menemanimu", "different songs kept you company", "首不同的歌陪伴了你"), style = MemoryBody)
                    }
                    JournalView.MINUTES -> CenterText {
                        Text(mupaTr("Kamu mendengarkan", "You listened for", "你聆听了"), style = MemoryBody)
                        CountingNumber(data.minutes)
                        Text(mupaTr("menit bulan itu", "minutes that month", "分钟"), style = MemoryBody)
                    }
                    JournalView.TOP_SONG -> data.topSong?.let { top ->
                        BottomText(
                            title = top.track.title,
                            body = mupaTr("${top.track.artistName}. Diputar ${top.playCount} kali, paling sering bulan itu.", "${top.track.artistName}. Played ${top.playCount} times, the most that month.", "${top.track.artistName}。当月播放最多，共 ${top.playCount} 次。"),
                        )
                    }
                    // Kebiasaan hari dan jam dihitung dari seluruh riwayat, bukan hanya bulan ini.
                    JournalView.RHYTHM -> RhythmBeat(texts, field)
                    JournalView.HOURS -> HoursBeat(texts, field)
                    JournalView.CALENDAR -> CalendarView(
                        layout = layout,
                        data = data,
                        locale = locale,
                        canGoBack = month > firstMonth,
                        canGoForward = month < thisMonth,
                        isSharing = isSharing,
                        onMonth = { step ->
                            // Tombol yang diketuk beruntun bisa datang sebelum layar sempat memperbarui batasnya.
                            val next = month.plusMonths(step)
                            if (view == JournalView.CALENDAR && next in firstMonth..thisMonth) {
                                haptics.tick()
                                month = next
                                pendingDeal = true
                            }
                        },
                        onDay = { day ->
                            // Kalender yang sedang memudar masih menerima sentuhan.
                            if (view == JournalView.CALENDAR) {
                                haptics.click()
                                selectedDay = day
                                field.selectedDay = day
                                show(JournalView.DAY)
                            }
                        },
                        onReplay = { if (view == JournalView.CALENDAR) show(JournalView.SONGS) },
                        onShare = {
                            if (!isSharing) {
                                isSharing = true
                                scope.launch {
                                    covers.loadAll(context)
                                    val ok = shareJournalPoster(context, data, field, locale)
                                    isSharing = false
                                    if (!ok) Toast.makeText(context, mupaText("Gagal menyiapkan poster", "Couldn't prepare the poster", "无法生成海报"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                    JournalView.DAY -> data.days.getOrNull(selectedDay)?.let { day ->
                        DayView(
                            layout = layout,
                            day = day,
                            locale = locale,
                            onPlay = { from ->
                                if (view != JournalView.DAY) return@DayView
                                haptics.confirm()
                                onPlay(day.tracks.drop(from).map { it.track } + day.tracks.take(from).map { it.track })
                            },
                            onBack = { if (view == JournalView.DAY) show(JournalView.CALENDAR) },
                        )
                    }
                }
            }
        }
        val storyIndex = STORY.indexOf(view)
        if (storyIndex >= 0) {
            StoryBar(STORY.size, storyIndex, { progress.coerceIn(0f, 1f) }, onSkip = { show(JournalView.CALENDAR) }, onDismiss = onDismiss)
        } else {
            MemoryCloseButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding(), end = 4.dp),
            )
        }
    }
}

/** Tanggal memakai posisi 0..30; sisanya meramaikan layar dengan lagu bulan itu. */
private fun MemoryCoverField.fillMonth(data: JournalMonth, cache: HashMap<String, MemoryCover>): List<MemoryCover> {
    fun cover(track: Track) = cache.getOrPut(track.id) { MemoryCover(track) }
    val daily = data.days.map { day -> day?.tracks?.firstOrNull()?.track?.let(::cover) }
    val extra = data.days.filterNotNull().flatMap { it.tracks.drop(1).take(2) }.distinctBy { it.track.id }.take(12).map { cover(it.track) }
    val all = (daily.filterNotNull() + extra).distinct()
    cache.values.retainAll(all.toSet())
    for (i in 0 until MemoryCoverField.COUNT) {
        covers[i] = daily.getOrNull(i) ?: if (all.isEmpty()) null else all[i % all.size]
    }
    data.topSong?.let { covers[MemoryCoverField.HERO] = cover(it.track) }
    return (all + listOfNotNull(covers[MemoryCoverField.HERO])).distinct()
}

/** Posisi kalender dihitung sekali, dipakai bersama oleh kanvas sampul dan tombol tanggal. */
internal class JournalLayout(width: Dp, height: Dp, top: Dp, bottom: Dp, month: YearMonth) {
    val isWide = width > height
    val offset = month.atDay(1).dayOfWeek.value - 1
    private val rows = (offset + month.lengthOfMonth() + 6) / 7
    val gap = 6.dp
    private val usableTop = top + 52.dp
    private val usableHeight = height - usableTop - bottom - 12.dp
    private val sideWidth = if (isWide) width * 0.42f else 0.dp
    private val chrome = if (isWide) 28.dp else TITLE + WEEKDAYS + FOOTER
    val cell: Dp = minOf(
        (minOf(width - sideWidth, 480.dp) - 32.dp - gap * 6) / 7,
        (usableHeight - chrome - gap * rows) / rows,
    ).coerceAtLeast(20.dp)
    val gridWidth = cell * 7 + gap * 6
    val left = sideWidth + (width - sideWidth - gridWidth) / 2
    private val gridHeight = (cell + gap) * rows
    val titleTop = if (isWide) usableTop else usableTop + ((usableHeight - chrome - gridHeight) / 2).coerceAtLeast(0.dp)
    val weekdayTop = if (isWide) usableTop - 28.dp else titleTop + TITLE
    val gridTop = weekdayTop + WEEKDAYS
    val footerTop = if (isWide) titleTop + TITLE + 8.dp else gridTop + gridHeight + 10.dp
    val textLeft = if (isWide) 24.dp else left
    val textWidth = if (isWide) sideWidth - 24.dp else gridWidth

    val coverSize = minOf(if (isWide) sideWidth * 0.7f else width * 0.68f, height * if (isWide) 0.6f else 0.34f, 340.dp)
    val coverX = if (isWide) sideWidth / 2 else width / 2
    val coverY = if (isWide) height / 2 else top + 24.dp + coverSize / 2
    val sheetLeft = if (isWide) sideWidth else 0.dp
    val sheetTop = if (isWide) usableTop else coverY + coverSize / 2 + 28.dp

    fun cellX(day: Int): Dp = left + (cell + gap) * ((offset + day) % 7)
    fun cellY(day: Int): Dp = gridTop + (cell + gap) * ((offset + day) / 7)

    fun applyTo(field: MemoryCoverField, data: JournalMonth, px: (Dp) -> Float) {
        field.cells.fill(0f)
        data.days.forEachIndexed { i, day ->
            if (day != null && day.tracks.isNotEmpty()) {
                field.cells[i * 3] = px(cellX(i) + cell / 2)
                field.cells[i * 3 + 1] = px(cellY(i) + cell / 2)
                field.cells[i * 3 + 2] = px(cell)
            }
        }
        field.dayX = px(coverX)
        field.dayY = px(coverY)
        field.daySize = px(coverSize)
    }

    private companion object {
        val TITLE = 88.dp
        val WEEKDAYS = 28.dp
        val FOOTER = 190.dp
    }
}

private fun monthTitle(month: YearMonth, locale: Locale): String =
    month.format(DateTimeFormatter.ofPattern(if (locale.language == "zh") "yyyy年M月" else "LLLL yyyy", locale))
        .replaceFirstChar { it.titlecase(locale) }

@Composable
private fun CalendarView(
    layout: JournalLayout,
    data: JournalMonth,
    locale: Locale,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isSharing: Boolean,
    onMonth: (Long) -> Unit,
    onDay: (Int) -> Unit,
    onReplay: () -> Unit,
    onShare: () -> Unit,
) {
    val start = TextAlign.Start
    val hasDays = data.days.any { it != null }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.offset(layout.textLeft, layout.titleTop).width(layout.textWidth), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(monthTitle(data.month, locale), style = MemoryTitle.copy(fontSize = 30.sp, lineHeight = 34.sp, textAlign = start), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (hasDays) {
                        mupaTr("Ketuk satu hari untuk mengingatnya lagi", "Tap a day to relive it", "点按某一天重温回忆")
                    } else {
                        mupaTr("Belum ada rincian harian di bulan ini", "No daily details for this month", "这个月没有每日详情")
                    },
                    style = MemoryBody.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, textAlign = start),
                    color = MemoryMuted,
                )
            }
            MonthArrow(Icons.Rounded.ChevronLeft, mupaTr("Bulan sebelumnya", "Previous month", "上个月"), canGoBack) { onMonth(-1) }
            MonthArrow(Icons.Rounded.ChevronRight, mupaTr("Bulan berikutnya", "Next month", "下个月"), canGoForward) { onMonth(1) }
        }
        repeat(7) { i ->
            Text(
                text = DayOfWeek.of(i + 1).getDisplayName(DateTextStyle.SHORT, locale),
                style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                color = MemoryMuted,
                maxLines = 1,
                modifier = Modifier.offset(layout.left + (layout.cell + layout.gap) * i, layout.weekdayTop).width(layout.cell),
            )
        }
        val dayFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMMM", locale) }
        data.days.forEachIndexed { i, day ->
            DayCell(layout, i, day, data.month.atDay(i + 1).format(dayFormat), onDay)
        }
        Column(Modifier.offset(layout.textLeft, layout.footerTop).width(layout.textWidth), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val n = NumberFormat.getIntegerInstance(locale)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure(n.format(data.minutes), mupaTr("menit", "minutes", "分钟"), Modifier.weight(1f))
                Figure(n.format(data.plays), mupaTr("putaran", "plays", "次播放"), Modifier.weight(1f))
                Figure(data.topArtist ?: "-", mupaTr("artis teratas", "top artist", "最爱歌手"), Modifier.weight(1.3f))
            }
            if (hasDays) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MemoryButton(mupaTr("Kilas balik", "Replay", "回顾"), onReplay, Modifier.weight(1f), primary = true)
                    MemoryButton(if (isSharing) mupaTr("Menyiapkan...", "Preparing...", "生成中...") else mupaTr("Bagikan poster", "Share poster", "分享海报"), onShare, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DayCell(layout: JournalLayout, index: Int, day: ListeningDay?, date: String, onDay: (Int) -> Unit) {
    val shape = RoundedCornerShape(layout.cell * MemoryCover.CORNER)
    val top = day?.tracks?.firstOrNull()?.track
    val label = if (top == null) date else "$date, ${top.title}"
    Box(
        modifier = Modifier
            .offset(layout.cellX(index), layout.cellY(index))
            .size(layout.cell)
            .clip(shape)
            .then(
                if (top == null) {
                    Modifier.background(Color(0x14FFFFFF))
                } else {
                    Modifier.background(Brush.linearGradient(0f to Color.Transparent, 0.45f to Color.Transparent, 1f to Color(0xC0000000))).clickable { onDay(index) }
                },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Text(
            text = "${index + 1}",
            style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
            color = if (top == null) Color(0xFF9A9592) else MemoryInk,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MonthArrow(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = MemoryInk.copy(alpha = if (enabled) 1f else 0.25f), modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MemoryTitle.copy(fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.5).sp, textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Start), color = MemoryMuted, maxLines = 1)
    }
}

@Composable
private fun DayView(layout: JournalLayout, day: ListeningDay, locale: Locale, onPlay: (Int) -> Unit, onBack: () -> Unit) {
    val date = LocalDate.ofEpochDay(day.epochDay.toLong())
    val pattern = if (locale.language == "zh") "M月d日 EEEE" else "EEEE, d MMMM"
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(start = layout.sheetLeft + 20.dp, end = 20.dp, top = layout.sheetTop, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(date.format(DateTimeFormatter.ofPattern(pattern, locale)), style = MemoryTitle.copy(fontSize = 28.sp, lineHeight = 33.sp, textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val minutes = (day.seconds / 60).toInt()
            Text(mupaTr("${day.plays} putaran, $minutes menit", "${day.plays} plays, $minutes minutes", "${day.plays} 次播放，$minutes 分钟"), style = MemoryBody.copy(fontSize = 15.sp, textAlign = TextAlign.Start), color = MemoryMuted)
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(day.tracks, key = { _, item -> item.track.id }) { i, item ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPlay(i) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AsyncImage(
                        model = item.track.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x22FFFFFF)),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(item.track.title, style = MemoryBody.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.track.artistName, style = MemoryBody.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Start), color = MemoryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(playsLabel(item.playCount.toString()), style = MemoryBody.copy(fontSize = 13.sp), color = MemoryMuted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MemoryButton(mupaTr("Putar hari ini lagi", "Play this day again", "重播这一天"), { onPlay(0) }, Modifier.weight(1f), primary = true)
            MemoryButton(mupaTr("Kembali", "Back", "返回"), onBack)
        }
    }
}

/** Pintu masuk di Akun, dengan tiga sampul terakhir. */
@Composable
fun MusicJournalCard(stats: ListeningStatsSnapshot, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val locale = memoryLocale()
    val month = remember(stats.days) { journalMonth(stats, YearMonth.now()) }
    val filled = month.days.count { it != null }
    val art = remember(month) { month.days.filterNotNull().asReversed().mapNotNull { it.tracks.firstOrNull()?.track?.artworkUrl }.distinct().take(3) }
    val name = month.month.month.getDisplayName(DateTextStyle.FULL_STANDALONE, locale)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(mupaAppleTonalFill(strong = true))
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(mupaTr("Jurnal Musik", "Music Journal", "音乐日记"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = if (filled > 0) {
                    mupaTr("$filled hari penuh lagu di $name", "$filled days of music in $name", "$name 有 $filled 天音乐")
                } else {
                    mupaTr("Setiap hari disimpan sebagai sampul", "Every day kept as a cover", "每天都是一张封面")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
            art.forEachIndexed { i, url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.zIndex(3f - i).size(42.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
        }
    }
}

private suspend fun shareJournalPoster(context: Context, data: JournalMonth, field: MemoryCoverField, locale: Locale): Boolean {
    val covers = field.covers.copyOf(31)
    return sharePoster(context, "mupa_jurnal_${data.month}.png") { drawPoster(context, data, covers, locale) }
}

/** Seukuran story (9:16), jadi pas satu layar di Status WhatsApp dan Instagram. */
internal fun drawPoster(context: Context, data: JournalMonth, covers: Array<MemoryCover?>, locale: Locale): Bitmap {
    val width = 1080
    val margin = 72f
    val gap = 14f
    val offset = data.month.atDay(1).dayOfWeek.value - 1
    val rows = (offset + data.days.size + 6) / 7
    val cell = (width - margin * 2 - gap * 6) / 7
    val height = 1920
    // Tepi atas dan bawah dibiarkan kosong: di sana aplikasi story menaruh nama dan kolom balasannya.
    val gridTop = 520f + (6 - rows) * (cell + gap) / 2
    val figuresTop = gridTop + rows * (cell + gap) + 110f
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val glow = data.topSong?.let { top -> covers.firstOrNull { it?.track?.id == top.track.id }?.glow } ?: 0xFFB4391F.toInt()
    canvas.drawColor(0xFF0C0B0E.toInt())
    canvas.drawRect(
        0f, 0f, width.toFloat(), height.toFloat(),
        Paint().apply {
            isDither = true
            shader = RadialGradient(width / 2f, height * 0.4f, height * 0.62f, (glow and 0x00FFFFFF) or (0x70 shl 24), glow and 0x00FFFFFF, Shader.TileMode.CLAMP)
        },
    )
    val bold = posterFont(context, bold = true)
    val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF6F4EF.toInt(); typeface = bold }
    val muted = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCBC6C3.toInt(); textSize = 32f; typeface = posterFont(context, bold = false) }
    ink.textSize = 88f
    canvas.drawText(monthTitle(data.month, locale), margin, gridTop - 150f, ink)
    canvas.drawText(mupaText("Jurnal musik dari Mupa", "Music journal by Mupa", "来自 Mupa 的音乐日记"), margin, gridTop - 88f, muted)

    val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val block = Paint(Paint.ANTI_ALIAS_FLAG)
    val rect = RectF()
    data.days.forEachIndexed { i, day ->
        val x = margin + (offset + i) % 7 * (cell + gap)
        val y = gridTop + (offset + i) / 7 * (cell + gap)
        rect.set(x, y, x + cell, y + cell)
        val cover = covers[i].takeIf { day != null && day.tracks.isNotEmpty() }
        val art = cover?.large
        if (art != null) {
            canvas.drawBitmap(art, null, rect, picture)
        } else {
            block.color = cover?.argb ?: 0xFF2C201E.toInt()
            canvas.drawRoundRect(rect, cell * MemoryCover.CORNER, cell * MemoryCover.CORNER, block)
        }
    }

    val n = NumberFormat.getIntegerInstance(locale)
    ink.textSize = 58f
    val column = (width - margin * 2) / 3
    listOf(
        n.format(data.minutes) to mupaText("menit", "minutes", "分钟"),
        n.format(data.plays) to mupaText("putaran", "plays", "次播放"),
        (data.topArtist ?: "-") to mupaText("artis teratas", "top artist", "最爱歌手"),
    ).forEachIndexed { i, (value, label) ->
        val x = margin + column * i
        canvas.drawText(TextUtils.ellipsize(value, ink, column - 16f, TextUtils.TruncateAt.END).toString(), x, figuresTop, ink)
        canvas.drawText(label, x, figuresTop + 50f, muted)
    }
    data.topSong?.let { top ->
        ink.textSize = 46f
        canvas.drawText(mupaText("Paling sering diputar", "Most played", "播放最多"), margin, figuresTop + 170f, muted)
        val line = TextUtils.ellipsize("${top.track.title}, ${top.track.artistName}", ink, width - margin * 2, TextUtils.TruncateAt.END).toString()
        canvas.drawText(line, margin, figuresTop + 232f, ink)
    }

    return bitmap
}
