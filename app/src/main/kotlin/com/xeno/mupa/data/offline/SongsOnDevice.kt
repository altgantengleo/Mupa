package com.xeno.mupa.data.offline

import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.SongIndex
import com.xeno.mupa.core.model.Track

/** Lagu yang audionya sudah ada di HP: [downloads] dari Mupa dan [files] milik pengguna. */
@Immutable
class SongsOnDevice(val downloads: SongIndex = SongIndex.EMPTY, val files: SongIndex = SongIndex.EMPTY) {
    /** Rekamannya harus sama: video musik dengan intro panjang bukan pengganti lagunya. */
    operator fun contains(track: Track): Boolean = downloads.find(track, strict = true) != null || hasFile(track)

    fun hasFile(track: Track): Boolean = files.find(track, strict = true) != null
}
