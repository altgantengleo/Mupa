package com.xeno.mupa.data.genre

import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.designsystem.theme.mupaText

val MusicScene.localizedLabel: String
    get() = when (this) {
        MusicScene.GLOBAL_POP -> mupaText("Pop Global", "Global Pop", "全球流行")
        MusicScene.INDO_GALAU_INDIE -> mupaText("Pop & Indie Indonesia", "Indonesian Pop & Indie", "印尼流行与独立")
        MusicScene.INDIE_ALTERNATIVE -> mupaText("Indie & Alternatif", "Indie & Alternative", "独立与另类")
        MusicScene.JAZZ_CLASSICAL -> mupaText("Jazz & Klasik", "Jazz & Classical", "爵士与古典")
        MusicScene.UNKNOWN -> mupaText("Belum dikenal", "Unknown", "未知")
        else -> label
    }
