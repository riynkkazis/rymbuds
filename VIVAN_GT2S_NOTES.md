# Catatan Modifikasi VIVAN Infinity GT2s

Perubahan yang ditambahkan di ZIP ini:
1. **`Catalog.kt`**:
   - Menambahkan pengenalan bentuk `Kind.StemBuds` untuk `VIVAN Infinity GT2s`.
   - Tetap menggunakan driver jujur `Support.Basic` / `Family.Basic` (karena GT2s tidak merespons login JieLi RCSP).
2. **`AndroidPlatform.kt`**:
   - Menambahkan `probeBasicSpp(...)`: saat `VIVAN Infinity GT2s` terhubung, aplikasi otomatis mencatat ke Logbook:
     - Daftar UUID layanan Bluetooth (`services`)
     - Hasil baca baterai sistem Android (`sysBattery`)
     - Apakah socket RFCOMM SPP (`00001101-0000-1000-8000-00805f9b34fb`) mau terhubung dan apakah ada byte balasan otomatis dalam 1,8 detik (format HEX).
   - Memperjelas label log `JieLi SPP=` menjadi `SPP(00001101)=` agar tidak membingungkan.

## Cara Build di GitHub Actions
1. Upload/push isi folder `rymbuds-main` ini ke repository GitHub kamu.
2. Buka tab **Actions** → pilih **Android build** → klik **Run workflow**.
3. Setelah selesai, unduh artifact **`rymbuds-debug-apk`** lalu instal di HP Android.
4. Hubungkan **VIVAN Infinity GT2s**, buka Logbook di Rymbuds, lalu salin log **`GT2s probe`** untuk laporan GitHub Issue atau analisis lanjutan bersama ChatGPT.
