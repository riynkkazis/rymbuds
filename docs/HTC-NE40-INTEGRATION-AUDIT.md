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
