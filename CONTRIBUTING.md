# Ikut mengembangkan Mupa

## Menyiapkan
Perlu JDK 21 dan Android SDK 36. Kunci rilis tidak diperlukan untuk build debug.

```
./gradlew :app:assembleDebug
```

## Sebelum mengirim perubahan
Jalankan tes yang sama dengan CI:

```
./gradlew :streaming:api:test :streaming:innertube:test :streaming:jiosaavn:test :streaming:aggregator:test :playback:testDebugUnitTest :engine:local:testDebugUnitTest :app:testDebugUnitTest
```

- Satu commit untuk satu perubahan, dengan awalan `feat`, `fix`, `refactor`, `docs`, atau `chore`.
- Perbaikan bug disertai tes yang gagal sebelum diperbaiki. Tes yang sudah ada tidak dihapus atau dilonggarkan.
- Teks yang dilihat pengguna ditulis dalam tiga bahasa lewat `mupaTr` atau `mupaText`.
- Perubahan yang terasa oleh pengguna dicatat di [CHANGELOG.md](CHANGELOG.md).
- Usahakan file di bawah 1.000 baris. Pindahkan bagian yang berdiri sendiri ke file baru, dalam commit terpisah dari perubahan perilaku.
- Jangan menelan galat begitu saja: `runCatching` di fungsi `suspend` harus meneruskan `CancellationException`.
- Jangan pernah menyertakan kunci, kata sandi, `local.properties`, atau APK.

## Letak kode
| Modul | Isi |
|---|---|
| `app` | Tampilan, navigasi, penyimpanan data pengguna |
| `playback` | Layanan pemutar, cache, pemulihan jaringan, efek suara |
| `streaming` | Pencarian lagu dan alamat stream dari tiap penyedia |
| `core` | Model data dan komponen tampilan bersama |
| `engine` | Pustaka lagu lokal |
