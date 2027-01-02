package com.xeno.mupa.navigation

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf

/** Pemutar penuh menutupi layar. Selama itu tombol kembali miliknya, bukan milik halaman di bawahnya. */
val LocalIsPlayerOpen = staticCompositionLocalOf<() -> Boolean> { { false } }

/**
 * Seberapa penuh sebuah halaman bersampul menutupi bagian atas layar, 0..1. Strip gelap di belakang jam menyingkir sejauh itu,
 * supaya sampulnya sampai ke tepi atas. Dibaca saat menggambar.
 */
val LocalTopStripCover = staticCompositionLocalOf<MutableState<(() -> Float)?>?> { null }
