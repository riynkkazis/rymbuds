# Catatan Protokol VIVAN Infinity GT8 (JieLi RCSP)

Dokumentasi hasil *capture* HCI snoop (`btsnoop_hci.log`) antara **WOOK Sound** dan **VIVAN Infinity GT8**.

## Ringkasan Teknis
- **Chipset Bluetooth**: Zhuhai Jieli Technology (`0x05D6`)
- **Alamat BLE**: `AB:E1:74:FC:66:61`
- **Transport Kontrol**: Bluetooth Classic **RFCOMM / SPP (`ch=2`)** (bukan BLE GATT `0xAE00`–`0xAE02`)
- **Transport Audio/HFP**: RFCOMM `ch=8` (`AT+IPHONEACCEV=1,1,4` → 50%)
- **Catatan Baterai Case**: Firmware TWS dan aplikasi resmi WOOK Sound **tidak melaporkan persentase baterai charging case** (byte ke-3 selalu `0x00`).

## Format Frame JieLi RCSP
```text
FE DC BA | <flags> | <opcode> | <len 2B BE> | <sn> | <payload...> | EF
```
- `flags`: `C0` = perintah, `00` = balasan, `80` = push/notifikasi dari TWS
- `sn`: *sequence number* 1 byte (`00`–`FF`), dinaikkan setiap perintah baru

## Handshake Autentikasi
Saat membuka koneksi RFCOMM baru, terjadi pertukaran tantangan 16-byte:
- `00 <16 byte random>`
- `01 <16 byte response>`
- `02 70 61 73 73` (`"pass"`)

## Daftar Kode Kontrol

### 1. Kontrol Kebisingan (`opcode 0x08`)
| Mode | Paket Hex |
|---|---|
| Standar (Off) | `FE DC BA C0 08 00 0D <sn> FF 0A 0D 00 00 00 00 00 00 00 00 00 EF` |
| Hilangkan Bising (ANC) | `FE DC BA C0 08 00 0D <sn> FF 0A 0D 01 40 00 40 00 40 00 40 00 EF` |
| Transparan | `FE DC BA C0 08 00 0D <sn> FF 0A 0D 02 40 00 40 00 40 00 40 00 EF` |

### 2. Mode Game / Low Latency (`opcode 0xC0`)
| Status | Paket Hex |
|---|---|
| OFF | `FE DC BA C0 C0 00 04 <sn> 02 05 01 EF` |
| ON | `FE DC BA C0 C0 00 04 <sn> 02 05 02 EF` |

### 3. Temukan Perangkat (`opcode 0x19`)
| Aksi | Paket Hex |
|---|---|
| Stop | `FE DC BA C0 19 00 07 <sn> 01 00 00 00 00 01 EF` |
| Play (Bunyikan) | `FE DC BA C0 19 00 07 <sn> 01 01 00 00 00 01 EF` |

### 4. Pengaturan Tombol Sentuh (`opcode 0xC0`)
Format:
```text
FE DC BA C0 C0 00 06 <sn> 04 02 <sisi> <gestur> <aksi> EF
```
- **Sisi**: `01` = Kiri, `02` = Kanan
- **Gestur**: `01` = Ketuk 1×, `02` = Ketuk 2×, `03` = Ketuk 3×
- **Aksi**:
  - `00` = Tidak Ada
  - `02` = Asisten Suara
  - `03` = Lagu Sebelumnya
  - `04` = Lagu Berikutnya
  - `05` = Putar/Jeda
  - `09` = Perbesar Volume
  - `0A` = Perkecil Volume
  - `0B` = Mode Game
  - `0C` = Ganti ANC

### 5. Equalizer 10-Band (`opcode 0x08`)
Format:
```text
FE DC BA C0 08 00 0F <sn> FF 0C 04 <preset> <b1..b10> EF
```
- 10 band frekuensi: `31, 63, 125, 250, 500, 1K, 2K, 4K, 8K, 16K`
- Nilai `<b1..b10>`: *signed int8* (two's complement), contoh `FE` = `-2`, `FC` = `-4`, `FA` = `-6`, `F8` = `-8`, `00` = `0`, `04` = `+4`, `0A` = `+10`
- Preset `09` = Flat / Default (`00` × 10)

### 6. Baca Baterai (`opcode 0xC1` / Push `0xC2`)
- **Query**: `FE DC BA C0 C1 00 05 <sn> FF FF FF FF EF`
- **Balasan (`0xC1`)**: `FE DC BA 00 C1 00 46 00 <sn> 04 00 <L> <R> <Case> ...`
  - `<L>`, `<R>`: persentase langsung (`0x14` = 20%, `0x28` = 40%, `0x32` = 50%)
  - `<Case>`: selalu `0x00`
- **Push berkala (`0xC2`)**: `FE DC BA 80 C2 00 13 <sn> 05 D6 ... <L> <R> <Case> <checksum> EF`

### 7. Query Status Sistem Lainnya (`opcode 0x07` & `0xFF`)
- `FE DC BA C0 07 00 06 <sn> FF 00 00 10 10 EF`
- `FE DC BA C0 07 00 06 <sn> FF 00 00 00 02 EF`
- `FE DC BA C0 07 00 06 <sn> FF 00 00 40 00 EF`
- `FE DC BA C0 07 00 06 <sn> FF 00 00 20 00 EF`
- `FE DC BA C0 03 00 06 <sn> FF FF FF FF 00 EF` (info fitur perangkat)
- `FE DC BA C0 FF 00 03 <sn> 07 FF EF` dan `09 FF EF` (ekstensi vendor)
