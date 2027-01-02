package com.xeno.mupa.core.model

/** Sampai V8.9, lagu dengan beberapa artis tersimpan dengan album "&" atau ",", yaitu pemisah nama artisnya. */
fun String?.storedAlbumTitle(): String? = this?.takeUnless { it.trim() == "&" || it.trim() == "," }
