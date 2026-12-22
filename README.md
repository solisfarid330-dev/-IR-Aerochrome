# IR-Aerochrome

An Android RAW-processing app for creating a Kodak Aerochrome-inspired false-color infrared look from DNG photographs captured with a modified Ricoh GXR S10.

## Current development status

- LibRaw 0.21.3 is pinned as the native DNG decoding engine.
- The three GXR sample DNGs have passed a desktop LibRaw decode smoke test.
- The Android app now has an initial DNG picker, JNI bridge, and preview screen.
- Android NDK compilation is checked by the Android build workflow; the first successful build and on-device decode are still pending verification.
- The first preview uses LibRaw's standard sRGB rendering. The Aerochrome color transform is a later processing stage.

## Capture configurations

- Full spectrum (no external filter)
- Tiffen Yellow 12
- Fotga variable IR-pass filter (530–750 nm)

## Repository layout

- `app/` — Android application and LibRaw JNI integration
- `raw-engine/` — earlier DNG inspection and parser experiments retained for reference
- `samples/` — original test DNGs
- `profiles/` — filter profiles and sample analysis
- `docs/` — technical notes and third-party notices

Original DNG files are opened read-only. The app copies a selected document into its private cache before native decoding.

## Privacy warning

This repository is public. Do not commit original photographs until you have checked their metadata and removed any GPS/location or other information you do not want publicly exposed.
