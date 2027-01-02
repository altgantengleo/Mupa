# Catatan Perubahan

Hanya perubahan yang terasa oleh pengguna atau penting bagi pengembang. Versi yang belum ada di
[GitHub Releases](https://github.com/altgantengleo/Mupa/releases) ditandai "belum dirilis".

## 9.0.0 (2027-01-02)

### Baru
- Audio Lab hidup: tiap suasana punya gambar yang bergerak sendiri. Bintang dan bulan di Night, titik yang mengitari kepala di 8D, batang yang naik turun di Warm.
- Halaman playlist dan album terbuka dari sampulnya, dengan tombol Siap Jalan yang menyebut perkiraan ukurannya sebelum mengunduh.
- Playlist dan koleksi yang terhapus bisa diurungkan.

### Berubah
- Semua halaman Pengaturan ditata ulang: satu gaya baris, kata yang lebih sederhana, dan judul yang melipat saat digulir. MupaEngine serta Data & Cadangan punya halaman baru.
- Gestur kembali menggeser halaman mengikuti jari di semua layar.
- Keluar dari akun YouTube sekarang meminta kepastian dulu.

### Diperbaiki
- Lagu yang sama tidak lagi muncul dua kali di Favorit, playlist, Unduhan, dan hasil cari, walaupun datang dari Spotify dan YouTube. Salinan yang sudah tersimpan dirapikan sendiri saat pertama dibuka.
- Hasil cari menaruh lagu aslinya di atas versi cover, dan tidak lagi memasukkan episode podcast sebagai lagu.
- Keterangan Slowed, Live, dan Remix tetap terlihat di judul lagu.
- Hemat Kuota dan batas ruang lagu langsung berlaku, juga setelah memulihkan cadangan.
- Album di Koleksi Tersimpan dibuka dulu, tidak langsung diputar.
- Blur di bilah bawah dan mini player tidak lagi hilang setelah Mupa dibuka ulang.
- Nama album dari radio tidak lagi berisi "&" atau ",".
- Lagu yang dimulai tanpa internet mendapat sampulnya di notifikasi begitu internet kembali.
- Putar lewat tombol headset tanpa membuka Mupa: lagu dan detik terakhir selalu diingat, dan EQ, efek, serta kecepatannya sama seperti di aplikasi.

### Pengembang
- Gradle 9.9, AGP 9.5, Kotlin 2.5, Compose 1.13, Navigation 2.10, Coil 3.7, dan Media3 1.11.
- `scripts/check_release_apk.py` menjalankan setiap kelas APK rilis lewat pemeriksa kode Android, juga di CI.
- Tes pemutar memakai sambungan `MediaController` sungguhan, supaya izin tombol yang hilang langsung ketahuan.

## 8.9.0 (terbit bersama 9.0.0)

### Diperbaiki
- Lagu tetap ketemu di sinyal lambat. Sebelumnya pencarian dibatalkan sesaat sebelum selesai lalu diulang dari nol, sehingga lagu terus memuat.
- Favorit, playlist, koleksi, riwayat putar, dan daftar unduhan lebih aman saat HP mati mendadak. Berkas yang tidak terbaca kini disalin dulu, tidak langsung tertimpa.
- Lagu Teratas di Cari tidak lagi berisi lagu yang tidak nyambung saat mengetik judul dan artis. Cari lewat potongan lirik tetap jalan.
- Reverb, 8D, EQ, dan penguat volume tidak lagi terpotong atau berbunyi "krek" saat kecepatan berubah, termasuk setelah crossfade menyamakan tempo.
- Mupa tidak lagi tertutup sendiri saat layar mati. Sebelumnya setiap crossfade membuat Android menganggap musik berhenti, lalu menolak Mupa tetap aktif di latar belakang.
- Memutar lagu dengan layar mati lebih ringan. Statistik dengar tidak lagi menebak ulang genre seluruh riwayat dan menulis ulang filenya setiap 5 detik.

### Pengembang
- Tes sinyal jelek: pencarian, pemutaran, dan unduhan diuji lewat server lokal yang bisa lambat, putus, diam, atau berpindah jaringan (`BadSignalServer`).
- Batas koneksi dan waktu jalur penting ada di satu tempat (`MupaHttpLanes`); nilainya tidak berubah. Parameter yang sudah tidak terpakai dibuang.
- Enam file terbesar dipecah menurut tugasnya: layar Cari, Beranda, dan Akun, pencari lagu (`InnerTubeCatalog`, `NewPipeFallback`), `MupaPlayerViewModel`, dan `MupaPlaybackService`. Kode hanya dipindah.
- Galat lint dibereskan; kode dan gambar yang tidak terpakai dihapus.

## 8.8.0 (terbit bersama 9.0.0)

### Baru
- Playlist Pintar: Sering Diputar 30 Hari, Lama Tak Didengar, Baru Difavoritkan, dan Belum Diunduh terisi sendiri. Bisa juga buat sendiri dengan 1-3 syarat: genre, artis, jumlah putar, terakhir diputar, atau status unduhan.
- Playlist Pintar bisa diunduh sekaligus lewat Siap Jalan, dan yang dibuat sendiri ikut tersimpan di cadangan.
- Urungkan: lagu yang dihapus dari playlist, antrean, atau favorit bisa dikembalikan ke posisi semula selama 5 detik.

### Berubah
- Terjemahan lirik mengikuti bahasa aplikasi, tidak lagi selalu Indonesia.
- Slider dan pilihan yang tersisa di Pengaturan, keluaran audio, Timer Tidur, dan AutoEQ ikut bergerak cair.
- Jumlah favorit di Pustaka dan Akun sekarang sama.

### Diperbaiki
- Unduhan yang gagal karena jaringan buruk bisa dilanjutkan dari daftar Unduhan setelah internet pulih, mulai dari bagian yang terputus.
- Riwayat putar menyimpan panjang lagu yang benar. Sebelumnya lama mendengarkan terpakai sebagai panjang lagu, sehingga lagu yang benar bisa ditolak saat diputar atau diunduh.
- Lagu yang diputar punya jalur koneksi sendiri, jadi tidak lagi mengantre di belakang Beranda saat sinyal jelek.
- MupaEngine: batas koneksi langsung menyesuaikan saat mode atau jaringan berganti, dan Optimalkan Koneksi benar-benar mengatur ulang sumber lagu.

## 8.7.0 (2027-01-01)

### Berubah
- Geser sampul di Beranda mengikuti jari sampai selesai, tanpa loncatan. Judul, warna, dan batas kedua sampul ikut bergerak.
- Sentakan pendek yang cepat juga mengganti lagu, dan geseran bisa disela kapan saja.
- Geser ke kanan di Beranda selalu ke lagu sebelumnya, tidak lagi mengulang lagu yang sedang diputar.
- Pilihan dan slider di Equalizer, Audio Lab, dan Efek bergerak cair: memanjang ke arah tujuan, lalu merapat. Tab pilihan di seluruh aplikasi ikut.
- Ganti bahasa melebur dari tampilan lama ke yang baru, tanpa tulisan yang melompat.
- Ganti sumber lirik lebih halus, dan lirik langsung terbuka di baris yang sedang dinyanyikan.
- Kartu Lirik: tema, baris yang dipilih, dan pratinjaunya berganti halus.

## 8.6.0 (terbit bersama 8.7.0)

### Baru
- Mix Kita: dua orang saling memindai kode QR dan mendapat satu mix yang sama, dengan angka kecocokan. Tanpa akun dan tanpa server.
- Daily Mix berisi 28 lagu yang tetap sama sepanjang hari, dengan halaman isi sendiri.
- Siap Jalan: unduh satu mix sekaligus, lengkap dengan perkiraan ukurannya.
- Musik tetap jalan saat internet hilang, memakai lagu yang sudah ada di HP.
- Hari Ini, Dulu: kartu kenangan di Beranda yang membuka Jurnal Musik.
- Pintasan di ikon aplikasi, dan layar tetap menyala saat lirik terbuka.
- Android Auto: buka mix, favorit, playlist, dan unduhan dari layar mobil, atau minta lagu lewat suara.
- Scrobble ke Last.fm, termasuk lagu yang didengar tanpa internet. Menunya baru tampil di build yang memakai kunci Last.fm; APK resmi 8.7.0 belum.

### Berubah
- Genre diambil dari katalog dan bisa dikoreksi sendiri. Lagu yang belum dikenal tidak lagi dihitung sebagai Pop.
- Tentang Artis terbuka lebih halus dan bisa digeser.
- Kilas Balik dipersingkat menjadi 28 detik dan menampilkan Top Genre.
- Kilas Balik dihitung per tahun. Selama Januari yang tampil tetap tahun lalu, dan tahun lama bisa dibuka lagi.
- Media3 naik dari 1.5.1 ke 1.7.1. Sesudah pemutaran gagal, notifikasi tetap ada dan bisa digeser.
- Ikon memuat hilang begitu lagu jalan lagi setelah internet pulih.
- Tombol Putar di Beranda melanjutkan lagu dari posisi terakhir, tidak lagi mengulang dari awal.
- Ikon putar dan jeda berganti halus dan langsung bereaksi saat ditekan.
- Lagu yang tidak ditemukan sumbernya dilewati otomatis, paling banyak tiga kali berturut-turut.

## 8.5.0 (terbit bersama 8.7.0)
- Kilas Balik dan Jurnal Musik baru, bisa dibagikan sebagai video.
- Antrean unduhan bertahan saat aplikasi ditutup, dengan aturan untuk data seluler.
- Audio Lab mendapat grafik EQ dan spektrum baru.
- Statistik di atas 2.500 pemutaran tetap dihitung.

## 8.4.1 (2026-12-30)
- Lagu yang ditolak sumbernya di tengah jalan dilanjutkan dari sumber lain.
- Pemutaran bertahan sampai 10 menit di latar belakang selama menunggu jaringan.
- Beranda lebih lega, dan bisa ditarik untuk menyegarkan.

## 8.4.0 (2026-12-29)
- Pemulihan saat sinyal ada tetapi tidak menjawab, dengan pesan dan tombol Coba lagi.
- Tombol berikutnya di headset tetap bekerja setelah pemutaran gagal.

## Lebih lama
Lihat [GitHub Releases](https://github.com/altgantengleo/Mupa/releases).
