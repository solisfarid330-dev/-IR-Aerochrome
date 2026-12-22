# RAW sample inspection — 2026-12-22

## Confirmed DNG structure

All three repository samples are genuine Ricoh GXR S10 DNG files. Their TIFF byte order is MM (big-endian). The primary raw SubIFD uses:

- TIFF compression: 1 (uncompressed)
- Photometric interpretation: 32803 (CFA)
- Samples per pixel: 1
- Bits per sample: 12
- CFA repeat: 2 × 2
- CFA pattern: [0, 1, 1, 2] (R, G / G, B)
- Black level: 0
- White level: 4095
- Strip offset: 98304

The full-spectrum and Yellow 12 samples are 3672 × 2748. The Fotga sample is 2760 × 2748. Their strip byte counts match width × height × 1.5, consistent with packed 12-bit pixels.

## Initial whole-frame measurements

| Sample | R site | G1 site | G2 site | B site |
|---|---:|---:|---:|---:|
| R0014846 — no external filter | 486.9 | 557.3 | 560.6 | 279.5 |
| R0014834 — Tiffen Yellow 12 | 249.6 | 251.4 | 253.6 | 50.6 |
| R0013371 — Fotga IR-pass | 957.0 | 639.8 | 651.4 | 402.5 |

These are raw-site averages, not RGB image averages. They are affected by scene content, exposure, lens/filter transmission, and illumination. They are not spectral-response measurements.

## Processing decisions

1. Keep original DNGs immutable.
2. Parse TIFF/DNG metadata and extract the raw CFA strip.
3. Decode packed 12-bit values with strict size checks.
4. Apply black/white normalization and demosaic using the RGGB pattern.
5. Apply an editable false-color matrix and tone curve.
6. Preserve rendering parameters as a sidecar recipe; export JPEG first.

## Current implementation boundary

The first code unit decodes the packed CFA strip once the DNG container parser has supplied the validated strip bytes. A complete DNG parser, demosaicer, Android UI, and export path remain to be implemented. No claim is made that the current sample statistics are final Aerochrome profiles.
