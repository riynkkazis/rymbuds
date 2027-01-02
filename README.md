# VIVAN Infinity GT8 Controller (Android)

Aplikasi Android pendamping (*custom companion app*) berbasis **Kotlin + Jetpack Compose** untuk mengontrol **VIVAN Infinity GT8** melalui protokol **JieLi RCSP** di atas Bluetooth Classic **RFCOMM (`ch=2`)**.

## Fitur Utama
- **Animasi Buds Prosedural (Jetpack Compose `Canvas`)** — bukan gambar statis!
  - Saat **tidak terhubung**: tutup *charging case* tertutup rapat, *earbud* tersimpan di dalam.
  - Saat **terhubung**: tutup *case* terbuka mulus, kedua *earbud* terangkat keluar dan **melayang lembut** (*floating bob*).
- **Popup Overlay di Luar Aplikasi**: muncul otomatis saat TWS terhubung (`SYSTEM_ALERT_WINDOW`), menampilkan animasi buds yang sama, baterai L/R, dan tombol cepat mode suara.
- **Notifikasi Terkontrol**: notifikasi persisten dengan indikator baterai L/R serta tombol langsung untuk **Standar**, **ANC**, **Transparan**, dan **Mode Game**.
- **Kontrol Lengkap (Verified Hex Codes)**:
  - Kontrol Kebisingan (`opcode 0x08`: Standar, ANC, Transparan)
  - Mode Game (`opcode 0xC0`, sub `02 05`)
  - Temukan Perangkat (`opcode 0x19`)
  - Pengaturan Tombol Sentuh Kiri/Kanan, 1×/2×/3×, 9 aksi (`opcode 0xC0`, sub `04 02`)
  - Ekualiser 10-band (`31 Hz`–`16 kHz`) + preset (`opcode 0x08`, sub `FF 0C 04`)
  - Pembaca baterai L/R (`opcode 0xC1` + push `0xC2`)
- **Dukungan 2 Bahasa**: Inggris (`values/strings.xml`) dan Indonesia (`values-in/strings.xml`).
- **Mode Simulasi / Preview**: kamu bisa langsung menguji animasi buka-tutup *case*, popup overlay, notifikasi, dan seluruh UI tanpa harus menunggu koneksi RFCOMM aktif.

## Catatan Autentikasi JieLi RCSP
Saat membuka koneksi RFCOMM baru ke VIVAN Infinity GT8, firmware melakukan pertukaran *challenge/response* 16-byte (`00 <16B>` / `01 <16B>` → `02 70 61 73 73` / `"pass"`). Antarmuka `RcspAuthenticator` sudah disiapkan di `VivanGt8Client.kt` sehingga kamu bisa menempelkan implementasi autentikasi JieLi RCSP resmi atau *open-source* tanpa mengubah lapisan UI maupun protokol kontrol.

## Cara Build
1. Buka folder `vivan-gt8-controller` di **Android Studio** (Giraffe / Hedgehog / Jellyfish / Ladybug atau lebih baru).
2. Tunggu **Gradle Sync** selesai (JDK 17, `compileSdk = 35`, `minSdk = 26`).
3. Jalankan ke HP Android, lalu izinkan:
   - **Perangkat di sekitar** (*Nearby devices* / `BLUETOOTH_CONNECT`)
   - **Notifikasi** (`POST_NOTIFICATIONS`)
   - **Tampilkan di atas aplikasi lain** (*Display over other apps*) agar popup otomatis muncul di luar aplikasi.

## Struktur Kode
```text
app/src/main/java/com/vivan/gt8/
├── protocol/
│   ├── RcspProtocol.kt         # Semua konstanta hex & parser JieLi RCSP
│   └── VivanGt8Client.kt       # Koneksi RFCOMM, push listener & StateFlow
├── service/
│   ├── BluetoothEventReceiver.kt
│   ├── BudsControlService.kt   # Notifikasi kontrol cepat (ANC / Game Mode)
│   └── BudsOverlayService.kt   # Popup overlay di luar aplikasi + animasi buds
└── ui/
    ├── components/
    │   └── AnimatedEarbudsCase.kt  # Animasi prosedural Canvas (bukan gambar)
    └── screens/
        └── HomeScreen.kt       # Beranda, Pengaturan Tombol, Ekualiser, Temukan
```
