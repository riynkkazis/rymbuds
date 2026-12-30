# HTC NE40 Integration Audit — Rymbuds

## Status

**Partially integrated; vendor protocol not yet verified.** Rymbuds now has a dedicated `HtcNe40Buds` integration boundary and an exact Bluetooth-name matcher. It currently exposes only Android's standard connection and overall battery observations. It does not control the case display or vendor-specific settings. Rymbuds must not classify the HTC NE40 as a JieLi device solely because the supplied companion APK contains JieLi-related classes or native libraries. Those components may be shared, unused, or intended for another product family.

## Existing Rymbuds integration points

- Device-family matching is centralized in `core/src/commonMain/kotlin/app/riynkk/rymbuds/core/catalog/Catalog.kt`.
- Android transport/driver selection is handled by `android/src/main/kotlin/app/riynkk/rymbuds/android/AndroidPlatform.kt`.
- The current JieLi implementation is `core/src/commonMain/kotlin/app/riynkk/rymbuds/core/jieli/JieliBuds.kt`.
- The JieLi driver must only be selected when the NE40's protocol has been confirmed to be compatible.

## Required verification

1. Record the exact Bluetooth advertising name(s) for the earbuds and case.
2. Inspect BLE GATT services and characteristics exposed by the NE40.
3. Capture the companion app's BLE operations while changing one setting at a time.
4. Determine whether commands use BLE, SPP, a vendor service, authentication, or encrypted payloads.
5. Verify each feature independently: left/right battery, case battery, EQ, ANC/transparency, touch controls, firmware information, and case display.
6. Keep unverified features hidden or marked unsupported in the UI.

## Implementation plan

Extend the existing isolated `HtcNe40Buds` driver with a dedicated protocol implementation once the transport and command format are verified. Keep discovery, connection lifecycle, command framing, parsing, and feature capabilities separated. Add a precise HTC NE40 catalog matcher only after the device identity is confirmed.

Do not reuse the JieLi driver as a guess and do not copy proprietary DEX or native libraries from the companion APK into Rymbuds. Implement the protocol independently from observed behavior and documented interfaces.

## Acceptance criteria

- The NE40 is identified without matching unrelated HTC devices.
- Connection and disconnection are stable.
- Each exposed control is verified against the physical device.
- Unsupported features are not presented as working.
- Existing Rymbuds device drivers continue to work.
- Tests cover protocol framing, parsing, invalid responses, and disconnect handling.

## Current limitation

The available evidence is insufficient to implement a reliable NE40 command driver. The next required artifact is a BLE/GATT and command trace from the HTC companion app, or a protocol specification. Until then, this document records the safe integration boundary and audit plan; it does not claim the driver is implemented.

## Companion-app feature inventory (screenshots supplied 30 December 2026)

The four HTC companion-app screenshots establish the user-visible behavior that the Rymbuds NE40 integration is expected to reproduce. These are not speculative feature requests: they are visible controls in the installed HTC app for the paired device.

| Area | HTC app behavior to reproduce in Rymbuds |
|---|---|
| Device overview | Left earbud, charging case, and right earbud battery percentages; device identity |
| Find device | Last-known location card/map and a play-sound action |
| Equalizer | Normal, Batu, Ayah, Klasik, and Jazz presets; ten adjustable bands at 31, 63, 125, 250, 500, 1k, 2k, 4k, 8k, and 16k Hz |
| Gesture shortcuts | Independent left/right actions for single tap, double tap, and triple tap; screenshot shows play/pause, previous/next track, and game mode assignments |
| Case display | Change the charging-case wallpaper/watch-face |
| Device settings | Rename device and clear pairing/installation record |

The map card is a location feature, not proof that the earbuds contain GPS. Rymbuds should treat it as last-known phone/device location unless the actual protocol or app behavior demonstrates a different source. The play-sound action is a separate control and must be verified to reach the earbuds.

## Implementation status after screenshot review

The existing `HtcNe40Buds` class is only a safe connection/battery fallback. It does **not** implement the feature inventory above. The Android platform's generic `findSound` capability plays a phone-generated media tone; that is not yet proven equivalent to the HTC app's NE40-specific locate command. The current driver must not be described as a complete NE40 integration.

Implementation order:
1. Add/verify BLE GATT discovery and a transport that can read, write, and receive notifications on the NE40's actual service/characteristics.
2. Implement the vendor session/authentication and packet framing from captured NE40 traffic.
3. Implement battery and device identity, then equalizer presets/custom ten-band curve.
4. Implement left/right single/double/triple gesture assignments and game mode.
5. Implement the case display wallpaper and any case-specific settings.
6. Implement locate sound and last-known location behavior, keeping phone location separate from earbud commands.
7. Add protocol parser/encoder tests and hardware acceptance tests for every feature.

The HTC screenshots define expected behavior and labels. They do not expose the Bluetooth payloads, characteristic properties, authentication, or command IDs. The companion APK's JieLi SDK evidence is a lead, not sufficient proof that the NE40 uses the same RCSP transport or any particular UUID. Do not send guessed writes to the physical device.

## APK inspection evidence (30 December 2026)

The three supplied APK splits were re-opened and inspected as ZIP/Dex/native-library contents. SHA-256 fingerprints:

- `base.apk`: `829c5d59a266e36ad73024ad44a008f995f9b0f60e06c93695ae32458cdead4a`
- `split_config.arm64_v8a.apk`: `600dfe94f08235145555507c00582822ac8a9c09dc989f2d684778156cd4ccd0`
- `split_config.xxhdpi.apk`: `c908cb8d4ba5e8ca17b354ede9f777b7bf4129a5e794366bb830091d875627ea`

Confirmed inside the companion APK:

- JieLi SDK classes and native libraries, including `libjl_bluetooth.so`, `libjl_eq.so`, `libjl_enc.so`, `libjl_opus.so`, and `libjl_speex.so`.
- JieLi charging-case API classes: `ChargingCaseCmdHelper` and `ChargingCaseInfo`.
- JieLi advertising-data constants including `ADV_TYPE_BATTERY_QUANTITY` and `ADV_TYPE_LED_SETTINGS`.
- Generic headset configuration assets `manifest_headset_json.txt`, `ac693x_headset_json.txt` (AC6931), and `ac697x_headset_json.txt` (AC6971). The generic headset manifest describes TWS plus a charging bin and configurable LED effects.
- Candidate JieLi Bluetooth UUIDs embedded in the app include `0000ae00-0000-1000-8000-00805f9b34fb`, `0000ae01-0000-1000-8000-00805f9b34fb`, and `0000ae02-0000-1000-8000-00805f9b34fb`; additional UUIDs also occur.

**Interpretation:** this is materially stronger evidence that the HTC companion app bundles a JieLi-based accessory stack and charging-case support. It is still not proof that the specific HTC NE40 is an AC6931/AC6971 device, that it uses the AE00/AE01/AE02 GATT service, or that those case commands apply to the NE40. The APK contains multiple generic SDK configurations and other unrelated application components. No vendor command has therefore been sent by Rymbuds.

## Next protocol-validation step

Capture the NE40's actual GATT service/characteristic table while connected to the HTC app, then capture notification/write traffic for a harmless read-only status refresh and a case-screen setting change. Match those observed UUIDs and payloads to the SDK evidence above before implementing the BLE transport or charging-case commands. Do not use the AC6931/AC6971 JSON as a device profile until the NE40's chip/project identity is confirmed.


## Verified BLE GATT protocol findings (30 December 2026)

Live nRF Connect scan and companion-app DEX inspection confirmed that the HTC NE40 is **not** JieLi RCSP over classic SPP (`00001101`).

- **Chipset / Manufacturer ID:** Bluetrum Technology Co., Ltd (`0x0642`)
- **Advertising 16-bit Service UUID:** `0000fdb3-0000-1000-8000-00805f9b34fb` (`0xFDB3`)
- **Primary Control Service UUID:** `0000df97-0000-1000-8000-00805f9b34fb` (`0xDF97`)
- **Write Characteristic:** `0000df98-0000-1000-8000-00805f9b34fb` (`0xDF98`)
- **Notify Characteristic:** `0000df99-0000-1000-8000-00805f9b34fb` (`0xDF99`)
- **Frame Format:** `[0x88, 0x88, CMD, DIR, LEN, ...PAYLOAD]` (`DIR=0x01` App->Buds, `0x02` Buds->App)
- **Verified Live Battery Packet (`0xDF99`):** `88 88 01 02 04 00 3D 64 2E`
  - `flags=0x00`, `left=61% (0x3D)`, `right=100% (0x64)`, `case=46% (0x2E)` (matched AuraIntelli UI)

Implemented in `HtcNe40Protocol.kt`, `HtcNe40Buds.kt`, and `AndroidPlatform.kt` (`bleGatt`). Catalog support upgraded from `Support.Basic` to `Support.Battery` pending on-device verification of write payload enums for EQ (`0x06`), ANC (`0x07`), touch keys (`0x08`), and search (`0x0A`).
