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
