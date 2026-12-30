package com.xeno.mupa.ui.wrapped

import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Kalimat Kilas Balik, dipakai bersama oleh layar dan videonya. */
internal class WrappedTexts(private val stats: ListeningStatsSnapshot, displayName: String, year: Int) {
    val locale: Locale = Locale.forLanguageTag(MupaAppLanguageState.current.bcp47Tag)
    private val n = NumberFormat.getIntegerInstance(locale)
    private val name = displayName.ifBlank { mupaText("Pendengar", "Listener", "听众") }

    fun number(value: Int): String = n.format(value)
    fun plays(count: Int): String = number(count).let { mupaText("$it kali", "$it plays", "$it 次") }

    val hello = mupaText("Hai, $name.", "Hi, $name.", "你好，$name。")
    val intro = mupaText("Ini kilas balikmu.", "Here's your replay.", "这是你的回顾。")
    val summary = if (stats.totalPlays > 0) {
        val (plays, songs, artists) = Triple(number(stats.totalPlays), number(stats.uniqueTrackCount), number(stats.uniqueArtistCount))
        mupaText("$plays putaran, $songs lagu, $artists artis", "$plays plays, $songs songs, $artists artists", "$plays 次播放，$songs 首歌，$artists 位歌手")
    } else {
        mupaText("Putar beberapa lagu dulu supaya ceritanya terisi.", "Play a few songs first to fill your story.", "先播放几首歌，回顾就会出现。")
    }

    val year = mupaText("Semua lagu ini pernah menemanimu", "Every one of these songs kept you company", "这些歌都曾陪伴过你")

    val minutesIntro = mupaText("Bersama Mupa, kamu mendengarkan", "With Mupa, you listened for", "你用 Mupa 聆听了")
    val minutesBody = run {
        val days = (stats.totalMinutes / 1_440f).roundToInt()
        val streak = stats.longestStreakDays
        val spanId = if (days > 0) " Kalau disambung, sekitar $days hari tanpa berhenti." else ""
        val spanEn = if (days > 0) " That's about $days days non-stop." else ""
        val spanZh = if (days > 0) "相当于连续约 $days 天。" else ""
        mupaText("menit.$spanId Runtunan terpanjangmu $streak hari.", "minutes.$spanEn Your longest streak is $streak days.", "分钟。${spanZh}最长连续 $streak 天。")
    }

    val hasRhythm = stats.weekdayMinutes.any { it > 0 }
    val peakDay = stats.weekdayMinutes.indices.maxByOrNull { stats.weekdayMinutes[it] } ?: 0
    val peakHour: String = String.format(locale, "%02d.00", stats.peakHour)
    val peakHourLabel = mupaText("jam favorit", "peak hour", "高峰时段")

    fun dayName(day: Int, style: TextStyle = TextStyle.FULL): String = DayOfWeek.of(day + 1).getDisplayName(style, locale)

    fun rhythmTitle(day: Int): String = when {
        !hasRhythm -> mupaText("Belum ada hari favorit", "No favorite day yet", "还没有最爱的日子")
        day == peakDay -> dayName(day).let { mupaText("$it adalah harimu", "$it is your day", "$it 是你的日子") }
        else -> dayName(day)
    }

    fun rhythmBody(day: Int): String? {
        if (!hasRhythm) return null
        val minutes = number(stats.weekdayMinutes.getOrElse(day) { 0 })
        return if (day == peakDay) {
            mupaText("$minutes menit. Paling sering sekitar jam $peakHour.", "$minutes minutes. Mostly around $peakHour.", "$minutes 分钟，常在 $peakHour 左右。")
        } else {
            mupaText("$minutes menit", "$minutes minutes", "$minutes 分钟")
        }
    }

    /** Gelar pendengar mengikuti aturan di ListeningStatsRepository, dicocokkan lewat judul Indonesianya. */
    val persona: Pair<String, String> = when (stats.personaTitle) {
        "Penjaga Tengah Malam" -> mupaText("Penjaga tengah malam", "Midnight keeper", "午夜守护者") to
            mupaText("Saat dunia mulai sunyi, telingamu justru paling hidup.", "When the world goes quiet, your ears come alive.", "世界安静时，你的耳朵最清醒。")
        "Loyalis Garis Keras" -> mupaText("Setia tanpa syarat", "Loyal to the core", "死忠乐迷") to
            mupaText("Sekali jatuh cinta pada lagu, kamu mengulangnya tanpa bosan.", "Once you love a song, you never tire of it.", "一旦爱上一首歌，就百听不厌。")
        "Kolektor Eksploratif" -> mupaText("Pemburu lagu baru", "New music hunter", "新歌猎人") to
            mupaText("Selalu ada artis baru yang menyelip di antrean kamu.", "There's always a new artist in your queue.", "你的队列里总有新歌手。")
        "Penggerak Fajar" -> mupaText("Penggerak fajar", "Early riser", "晨光聆听者") to
            mupaText("Pagimu selalu dimulai dengan lagu.", "Your mornings always start with a song.", "你的早晨总以音乐开始。")
        "Kurator Senja" -> mupaText("Kurator senja", "Sunset curator", "黄昏策展人") to
            mupaText("Kamu paling menikmati lagu dari sore sampai malam.", "You enjoy music most from afternoon into night.", "从傍晚到夜里，是你最享受音乐的时光。")
        else -> mupaText("Penjelajah baru", "New explorer", "新探索者") to
            mupaText("Putar lebih banyak lagu untuk menemukan gelarmu.", "Play more songs to find your title.", "多听几首歌，找到你的称号。")
    }

    val artistTitle = stats.topArtists.firstOrNull()?.artistName ?: mupaText("Artis teratasmu masih rahasia", "Your top artist is still a mystery", "你的最爱歌手还是个谜")
    val artistBody = stats.topArtists.firstOrNull()?.let { top ->
        val share = (top.playCount * 100f / stats.historyPlays.coerceAtLeast(1)).roundToInt()
        val count = number(top.playCount)
        mupaText("Artis teratasmu, $count putaran atau $share%.", "Your top artist, with $count plays or $share%.", "你最爱的歌手，播放 $count 次，占 $share%。")
    }

    val songTitle = stats.topTracks.firstOrNull()?.track?.title ?: mupaText("Lagu nomor satumu belum terpilih", "No number one song yet", "还没有第一名的歌")
    val songBody = stats.topTracks.firstOrNull()?.let { top ->
        val count = number(top.playCount)
        val artist = top.track.artistName
        mupaText("$artist. Lagu nomor satumu, diputar $count kali.", "$artist. Your number one song, played $count times.", "$artist。你的第一名，播放 $count 次。")
    }

    val fiveTitle = mupaText("Lima lagu yang paling sering kembali", "Five songs you kept coming back to", "你反复聆听的五首歌")
    val record = stats.obsessionTrack?.takeIf { stats.obsessionSingleDayPlays > 1 }?.let {
        val count = stats.obsessionSingleDayPlays
        mupaText("Rekor sehari: ${it.track.title}, $count kali.", "One-day record: ${it.track.title}, $count plays.", "单日纪录：${it.track.title}，$count 次。")
    }

    private val taste = stats.tasteProfile
    val tasteTitle = taste.topGenres.firstOrNull()?.scene?.label?.let { mupaText("Seleramu condong ke $it", "You lean towards $it", "你偏爱 $it") }
        ?: mupaText("Seleramu masih terbentuk", "Your taste is still forming", "你的口味正在形成")
    val tasteMood = mupaText(
        "Energi ${taste.energyScore}%, ceria ${taste.moodValence}%",
        "Energy ${taste.energyScore}%, brightness ${taste.moodValence}%",
        "能量 ${taste.energyScore}%，明快 ${taste.moodValence}%",
    )

    val finaleTitle = mupaText("$year, dengan sepenuh hati", "$year, with all your heart", "$year，全心聆听")
    val figures = listOf(
        number(stats.totalMinutes) to mupaText("menit", "minutes", "分钟"),
        number(stats.totalPlays) to mupaText("putaran", "plays", "次播放"),
        (stats.topArtists.firstOrNull()?.artistName ?: "-") to mupaText("artis teratas", "top artist", "最爱歌手"),
    )
}
