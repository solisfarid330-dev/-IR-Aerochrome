# IR-Aerochrome

An Android RAW-processing app for creating a Kodak Aerochrome-inspired false-color infrared look from DNG photographs captured with a modified Ricoh GXR S10.

## Capture configurations

- Full spectrum (no external filter)
- Tiffen Yellow 12
- Fotga variable IR-pass filter (530–750 nm)
- Visible-light / IR-cut-filter reference (kept separately)

## Repository layout

- `app/` — Android application
- `raw-engine/` — DNG decoding and image-processing pipeline
- `samples/` — original test DNGs, organized by capture configuration
- `profiles/` — filter profiles and color-calibration data
- `docs/` — technical notes and project documentation

## Development notes

The goal is a genuine RAW-based workflow, not simply an RGB overlay. Original DNG files should remain untouched; edits should be reproducible from saved processing parameters.

## Privacy warning

This repository is currently public. Do not upload original photographs until you have checked their metadata and removed any GPS/location or other information you do not want publicly exposed. Anyone can view and download files committed here.
