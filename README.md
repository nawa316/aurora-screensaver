# Aurora Screensaver

[![Build & Release](https://github.com/nawa316/aurora-screensaver/actions/workflows/build.yml/badge.svg)](https://github.com/nawa316/aurora-screensaver/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/nawa316/aurora-screensaver)](https://github.com/nawa316/aurora-screensaver/releases/latest)

Screensaver Android dengan **jam besar**, **cuaca langsung**, dan **galeri foto
lokal yang berganti otomatis**. Dibangun tanpa Gradle/AndroidX — hanya API
framework — sehingga bisa dibangun langsung dari Termux, dan APK rilis dibuat
otomatis oleh GitHub Actions.

<p align="center">
  <img src="res/mipmap-xxxhdpi/ic_launcher.png" width="128" alt="Ikon Aurora Screensaver">
</p>

## Unduh

APK terbaru ada di halaman **[Releases](../../releases/latest)**.

## Fitur

- Jam `HH:mm` + detik, tanggal dalam bahasa Indonesia (24 jam).
- **Busur langit animasi**: matahari bergerak dari terbit ke terbenam dan bulan
  dari terbenam ke terbit, lengkap dengan jam terbit/terbenam dari Open-Meteo,
  glow berdenyut, dan bintang berkelip di malam hari.
- Cuaca saat ini dari **Open-Meteo** (gratis, tanpa API key):
  suhu, suhu terasa, kelembapan, kecepatan angin, label & emoji kondisi.
- Galeri foto dari folder pilihan lewat **Storage Access Framework**:
  - membaca subfolder hingga 2 tingkat, maksimal 600 foto;
  - urutan acak, crossfade 1,4 detik, efek Ken Burns (zoom/geser halus);
  - foto di-decode sesuai ukuran layar agar hemat memori.
- Fullscreen immersive, layar tetap menyala, layout menyesuaikan potret/lanskap.
- Bisa dipakai sebagai **screensaver sistem (Daydream)** dari Pengaturan tablet.
- Cuaca di-refresh tiap 15 menit; saat gagal, dicoba lagi tiap 60 detik.
- Foto tidak pernah diunggah. Hanya nama kota/koordinat yang dikirim ke Open-Meteo.

## Instalasi

1. Unduh `AuroraScreensaver.apk` dari **[Releases](../../releases/latest)**.
2. Buka file APK di pengelola berkas, izinkan "Install unknown apps" bila diminta.
3. Buka **Aurora Screensaver**.

Dari Termux:

```bash
termux-open ~/storage/downloads/AuroraScreensaver.apk
```

## Cara pakai

1. Buka **Aurora Screensaver**.
2. Ketuk ikon **⚙** di kiri atas (atau tekan lama di area kosong).
3. Isi **kota** (mis. `Bandung`, `Jakarta`, `Yogyakarta`).
4. Ketuk **Pilih folder foto**, lalu pilih folder berisi foto.
5. Atur **jeda antar foto** (3–600 detik), lalu **Simpan**.
6. Ketuk kartu cuaca untuk memperbarui cuaca saat itu juga.
7. Tombol **Back** untuk keluar.

## Menjadikan screensaver tablet (Daydream)

Aplikasi menyediakan `DreamService`, sehingga bisa dipilih sebagai screen saver
sistem:

1. Buka **Pengaturan → Layar (Display) → Screen saver / Screensaver**.
2. Pilih **Aurora Screensaver**.
3. Atur kapan screensaver mulai (mis. saat di-charge atau di-dock).
4. Ketuk **Pratinjau / Preview** untuk mencoba.

Pintasan dari aplikasi: ketuk **⚙ → "Aktifkan di pengaturan screensaver tablet"**.

Catatan:

- Di sebagian tablet Samsung menu ini ada di **Pengaturan → Layar → Screen
  saver**. Jika pilihan tersebut tidak ada sama sekali, One UI perangkat itu
  tidak menyediakan Daydream pihak ketiga; aplikasi tetap bisa dipakai
  fullscreen dan layar tidak akan mati.
- Screensaver memakai pengaturan yang sama dengan aplikasi (kota, folder foto,
  jeda). Pilih folder foto lebih dulu lewat **⚙**.
- Saat berjalan sebagai screensaver, tampilan bersifat non-interaktif: sentuhan
  akan mengakhiri screensaver sesuai kebijakan sistem.

## Build lokal (Termux)

```bash
git clone https://github.com/nawa316/aurora-screensaver.git
cd aurora-screensaver
pkg install aapt zipalign openjdk-17 python3   # sekali saja
./tools/fetch-tools.sh                          # android.jar, r8, apksig
./build.sh
```

Hasil: `AuroraScreensaver.apk`.

`build.sh` otomatis memakai `aapt`/`zipalign` dari Termux dan `r8.jar` +
`apksig.jar` dari `tools/`. Di Linux dengan Android SDK, skrip yang sama memakai
`aapt2`, `d8`, `zipalign`, dan `apksigner` dari `$ANDROID_HOME`.

## GitHub Actions & rilis otomatis

Workflow ada di `.github/workflows/build.yml`:

- **Push / PR** → build APK dan unggah sebagai artifact.
- **Push tag `v*`** → build + buat **GitHub Release** dan lampirkan APK.

Contoh merilis versi baru:

```bash
git tag -a v1.0.1 -m "Aurora Screensaver v1.0.1"
git push origin v1.0.1
```

### Tanda tangan rilis

Workflow memakai GitHub Secrets berikut (sudah diatur untuk repo ini):

| Secret | Isi |
| --- | --- |
| `KEYSTORE_BASE64` | keystore yang di-`base64` |
| `KEYSTORE_PASSWORD` | sandi keystore |
| `KEY_ALIAS` | alias kunci |
| `KEY_PASSWORD` | sandi kunci |

Jika secret tidak tersedia (mis. PR dari fork), workflow membuat keystore debug
sementara agar build tetap berhasil. **Jangan pernah commit keystore** — sudah
di-ignore oleh `.gitignore`.

Untuk repo sendiri, atur secret dengan:

```bash
base64 -w0 tools/aurora.keystore | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD --body 'sandi-anda'
gh secret set KEY_ALIAS --body 'aurora'
gh secret set KEY_PASSWORD --body 'sandi-anda'
```

## Struktur

```
.github/workflows/build.yml   CI: build + release saat tag v*
AndroidManifest.xml
res/                          string, tema, ikon mipmap
src/com/aurora/screensaver/
  ScreensaverView.java        UI bersama: jam, cuaca, slideshow, pengaturan
  MainActivity.java           host fullscreen interaktif
  AuroraDreamService.java     entri Daydream / screen saver sistem
  Slideshow.java              crossfade + Ken Burns, decode di background
  PhotoStore.java             baca daftar & decode foto dari SAF
  WeatherService.java         klien Open-Meteo (geocoding + forecast)
  Weather.java / WeatherCodes.java
  ScrimView.java              gradasi gelap agar teks terbaca
  CelestialView.java          busur matahari/bulan + bintang
  Prefs.java
tools/
  fetch-tools.sh              unduh android.jar, r8, apksig, json
  gen_icon.py                 pembuat ikon PNG tanpa dependensi
  Sign.java / Verify.java     penandatangan & verifikasi APK
  WeatherTest.java            uji klien cuaca di desktop
build.sh
```

## Teknis

- Package: `com.aurora.screensaver`
- `minSdkVersion 24` (Android 7.0), `targetSdkVersion 29`, compile SDK 33
- Tanpa dependency runtime eksternal; JSON memakai `org.json` bawaan Android.
- Foto memakai izin persistable `ACTION_OPEN_DOCUMENT_TREE`.
- Data cuaca: `api.open-meteo.com` dan `geocoding-api.open-meteo.com`.
  `daily=sunrise,sunset` dipakai untuk posisi matahari/bulan.
- Screensaver sistem memakai `DreamService` dengan
  `android.permission.BIND_DREAM_SERVICE`; logic UI dipakai bersama lewat
  `ScreensaverView`.

## Batasan / ide lanjutan

- Belum berupa **Daydream** sistem (Settings → Screen saver); saat ini berupa
  activity fullscreen. Bisa ditambahkan `DreamService` dengan layout yang sama.
- Ikon masih legacy (bukan adaptive icon).
- Belum ada pilihan format 12 jam atau mode gelap/terang otomatis.
- Belum ada cache daftar foto; folder dipindai saat aplikasi dibuka.
