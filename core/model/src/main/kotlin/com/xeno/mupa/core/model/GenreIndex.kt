package com.xeno.mupa.core.model

/**
 * Genre satu artis menurut katalog. [songs] memakai judul ternormalisasi, karena satu artis bisa lintas genre.
 * [scene] null berarti katalog sudah ditanya tetapi tidak memberi jawaban yang bisa dipakai.
 */
data class ArtistGenre(
    val scene: MusicScene?,
    val songs: Map<String, MusicScene> = emptyMap(),
    /** Dipilih sendiri oleh pengguna: mengalahkan sumber lain dan tidak pernah ditimpa. */
    val pinned: Boolean = false,
    val checkedAtMs: Long = 0L,
)

/** Satu lagu dari hasil pencarian katalog. */
data class CatalogSongGenre(
    val title: String,
    val artistId: String,
    val artistName: String,
    val genreName: String?,
)

/** Genre hasil katalog yang dipakai bersama oleh statistik, Mupa Brain, dan pencarian. Diisi dari penyimpanan aplikasi. */
object GenreIndex {
    @Volatile
    private var artists: Map<String, ArtistGenre> = emptyMap()

    /** Berubah setiap kali isi indeks diganti, supaya genre yang disimpan di luar tahu harus dihitung ulang. */
    @Volatile
    var version: Int = 0
        private set

    @Synchronized
    fun replaceAll(entries: Map<String, ArtistGenre>) {
        artists = entries
        version++
    }

    fun entry(artistKey: String): ArtistGenre? = artists[artistKey]

    fun sceneOf(title: String, artist: String): MusicScene? {
        val found = artists[SmartQueueFilter.extractPrimaryArtist(artist)] ?: return null
        return if (found.pinned) found.scene else found.songs[SmartQueueFilter.normalizeTitle(title)] ?: found.scene
    }

    fun isPinned(artist: String): Boolean = artists[SmartQueueFilter.extractPrimaryArtist(artist)]?.pinned == true
}

/** Menerjemahkan nama genre katalog ke [MusicScene] dan memilih genre yang mewakili satu artis. */
object CatalogGenreResolver {
    // Urutan penting: "Hardcore Rap" adalah hip-hop, "Alternative Rap" juga, dan "Indo Pop" bukan pop global.
    private val rules: List<Pair<Regex, MusicScene>> = listOf(
        Regex("""anime|j-?pop|japan|enka|kayokyoku|vocaloid""") to MusicScene.JP_ANIME,
        Regex("""k-?pop|korean|trot""") to MusicScene.KPOP,
        Regex("""indo|dangdut|keroncong""") to MusicScene.INDO_GALAU_INDIE,
        Regex("""phonk""") to MusicScene.PHONK_DRIFT,
        Regex("""hip-?hop|\brap\b|\btrap\b|\bdrill\b""") to MusicScene.HIPHOP_TRAP,
        Regex("""r&b|soul|\bfunk\b|motown""") to MusicScene.RNB_SOUL,
        Regex("""lo-?fi|ambient|new age|easy listening|downtempo|chill""") to MusicScene.CHILL_LOFI,
        Regex("""jazz|classical|piano|opera|orchestral|instrumental""") to MusicScene.JAZZ_CLASSICAL,
        Regex("""hardstyle|hardtek""") to MusicScene.HARDTEKK_HARDSTYLE,
        Regex("""electronic|dance|house|techno|trance|dubstep|jungle|drum|garage|edm|electronica""") to MusicScene.EDM_ELECTRONIC,
        Regex("""latin|reggaeton|latino|urbano|salsa|bachata|sertanejo|\bmpb\b|baile""") to MusicScene.LATIN,
        Regex("""country|americana|bluegrass""") to MusicScene.COUNTRY,
        Regex("""indie|alternative|singer|folk""") to MusicScene.INDIE_ALTERNATIVE,
        Regex("""rock|metal|punk|grunge|hardcore""") to MusicScene.ROCK_METAL,
        Regex("""pop|vocal""") to MusicScene.GLOBAL_POP,
    )

    fun sceneFor(genreName: String?): MusicScene? {
        val name = genreName?.trim()?.lowercase().orEmpty()
        return if (name.isEmpty()) null else rules.firstOrNull { it.first.containsMatchIn(name) }?.second
    }

    /**
     * [heardTitles] adalah judul yang benar-benar didengar pengguna. Dipakai memilih artis yang tepat saat
     * beberapa artis bernama sama persis.
     */
    fun resolve(
        artistName: String,
        results: List<CatalogSongGenre>,
        heardTitles: Collection<String>,
        nowMs: Long,
    ): ArtistGenre {
        val key = SmartQueueFilter.extractPrimaryArtist(artistName)
        val sameName = results.filter { SmartQueueFilter.extractPrimaryArtist(it.artistName) == key }
        val heard = heardTitles.mapTo(HashSet()) { SmartQueueFilter.normalizeTitle(it) }
        val byArtist = sameName.groupBy { it.artistId }
        val matched = byArtist.values
            .map { songs -> songs to songs.count { SmartQueueFilter.normalizeTitle(it.title) in heard } }
            .maxByOrNull { it.second }
            ?.takeIf { it.second > 0 }
            ?.first
        // Tanpa judul yang cocok dan ada beberapa artis senama, lebih baik tidak menebak.
        val songs = matched ?: byArtist.values.singleOrNull().orEmpty()

        val isIndonesian = IndonesianTitles.looksIndonesian(songs.map { it.title })
        fun refine(scene: MusicScene): MusicScene = when {
            isIndonesian && (scene == MusicScene.GLOBAL_POP || scene == MusicScene.INDIE_ALTERNATIVE) -> MusicScene.INDO_GALAU_INDIE
            scene == MusicScene.EDM_ELECTRONIC || scene == MusicScene.HIPHOP_TRAP ->
                if (MupaTasteClassifier.isPhonkArtist(artistName)) MusicScene.PHONK_DRIFT else scene
            else -> scene
        }

        val scenes = songs.mapNotNull { song -> sceneFor(song.genreName)?.let { song to refine(it) } }
        val main = scenes.groupingBy { it.second }.eachCount().maxByOrNull { it.value }?.key
        return ArtistGenre(
            scene = main,
            songs = scenes.filter { it.second != main }.associate { SmartQueueFilter.normalizeTitle(it.first.title) to it.second },
            checkedAtMs = nowMs,
        )
    }
}

/** Katalog menulis banyak artis Indonesia hanya sebagai "Pop", jadi bahasanya dibaca dari judul lagu mereka. */
object IndonesianTitles {
    private const val MIN_TITLES = 2
    private val notLetters = Regex("""[^\p{L}]+""")
    private val brackets = Regex("""[(\[].*""")

    // Hanya kata yang tidak lazim di judul bahasa Inggris, Spanyol, Prancis, atau Portugis.
    private val words = (
        "yang aku kamu dari untuk dengan tak tidak cinta hati rindu jangan ini itu akan saat bila jika satu pergi kembali " +
            "kita mereka tanpa hanya masih sudah pernah selalu bukan siapa kau tentang malam hari hujan sendiri kasih " +
            "sayang jiwa rumah jalan mimpi dunia waktu seperti karena bersama terakhir semua sampai hilang bintang langit " +
            "matahari senja lama baru indah luka sepi separuh takkan cerita nyaman bisa dulu nanti esok"
        ).split(' ').toSet()

    fun looksIndonesian(titles: List<String>): Boolean =
        titles.distinct().count { title -> hasIndonesianWord(title) } >= MIN_TITLES

    fun wordCount(title: String): Int =
        brackets.replace(title.lowercase(), " ").split(notLetters).toSet().count { it in words }

    private fun hasIndonesianWord(title: String): Boolean = wordCount(title) > 0
}
