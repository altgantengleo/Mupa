# Keamanan

## Melaporkan celah
Pakai **Report a vulnerability** di tab [Security](https://github.com/altgantengleo/Mupa/security) bila tersedia.
Kalau tidak, buat issue yang hanya meminta jalur kontak pribadi, tanpa menuliskan rincian celahnya.

Sertakan versi Mupa, versi Android, dan langkah untuk mengulanginya. Jangan sertakan cookie, token, atau data akun.

## Versi yang didukung
Hanya rilis terbaru di [GitHub Releases](https://github.com/altgantengleo/Mupa/releases).

## Memeriksa APK
Unduh hanya dari GitHub Releases resmi. Sidik jari SHA-256 sertifikat penanda tangan:

```
212696376a89e514911826291a08d038813bcc310ea5affb1ef4b63eda5d38e5
```

```
apksigner verify --print-certs Mupa-arm64-<versi>.apk
```
