# rymbuds — Kontrol Penuh HTC NE40 (Android Studio)

Aplikasi Android native berbasis **Kotlin + Jetpack Compose** dengan aksen warna **merah crimson** (`#E53935` / `#FF1744`) untuk mengontrol headset TWS **HTC NE40**.

## Fitur Lengkap
- **Animasi HTC NE40 Asli**: Casing tertutup dengan layar jam standby merah saat *disconnected*, dan casing terbuka dengan kedua earbud melayang + glow merah saat *connected*.
- **Bluetooth Classic & BLE Scanner**: Deteksi otomatis perangkat `HTC NE40`, pemantauan status koneksi, dan pembacaan baterai L / R / Case.
- **Kontrol Kebisingan**: Normal, Noise Reduction, dan Transparency Mode.
- **Equalizer & Audio Engine Nyata**: Preset EQ + slider band, Bass Boost, dan Virtualizer terhubung ke `android.media.audiofx.Equalizer`.
- **Rotary Volume & Media Control**: Play/Pause, Next/Previous, dan slider volume real-time.
- **Mode Game Low-Latency**: Toggle sinkronisasi audio-video.
- **AI Real-Time Translation Hub**: Mode Face-to-Face & Multilingual Meeting via `SpeechRecognizer` + `TextToSpeech`.
- **Find My Earbuds**: Nada beep stereo (Kiri, Kanan, atau Keduanya).
- **Kustomisasi Touch Control**: Atur Double-tap, Triple-tap, dan Long-press L/R.
- **Smart Charging Case Settings**: Kecerahan layar, timeout, haptic knob, dan pilih wallpaper.
- **Remote Camera Shutter**: Peluncur kamera cepat.
- **BLE / GATT Inspector**: Inspeksi seluruh UUID Service & Characteristic perangkat.
- **Report a Problem & Diagnostik Lengkap** *(Tab Perangkat → Report a Problem)*:
  - Pemindaian otomatis (Bluetooth, Izin, Mic, Koneksi, AudioEffect EQ, SpeechRecognizer, Volume, GATT Services, dan Riwayat Crash).
  - Perekam log event & *uncaught crash handler* permanen.
  - Tombol **Salin Laporan** (format Markdown lengkap untuk ditempel di mana saja).
  - Tombol **Kirim ke Issue** (membuka langsung halaman `issues/new` GitHub repository Anda dengan judul & isi laporan otomatis terisi).
  - Tombol **Bagikan** (WhatsApp, Email, dll.).

## Signed Release APK dengan Keystore di GitHub Actions
Workflow `.github/workflows/build-apk.yml` sudah dikonfigurasi langsung menggunakan nama **Repository Secrets** Anda:
- `RYM_KEYSTORE` (file `.jks` / `.keystore` dalam format base64)
- `RYM_STORE_PASS`
- `RYM_KEY_ALIAS`
- `RYM_KEY_PASS`

Jika keempat secret tersebut tersedia di GitHub, workflow otomatis menghasilkan **signed `app-release.apk`** di artifact `rymbuds-release-apk` dan langsung menghapus file keystore setelah build selesai. Jika belum tersedia, workflow otomatis fallback ke `app-debug.apk`.
