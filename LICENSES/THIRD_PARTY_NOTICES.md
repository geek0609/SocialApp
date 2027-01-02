# Third-Party Licenses and Distribution Notices

SocialApp itself is licensed under the MIT License (see [LICENSE](../LICENSE)).

## Embedded Third-Party Assets

### Material Icons Vector Subset (`shared/src/commonMain/kotlin/net/nosial/socialapp/ui/icons/`)

The local icon subset under `shared/src/commonMain/kotlin/net/nosial/socialapp/ui/icons/` is extracted from Google Material Design Icons via JetBrains Compose Material Icons Extended (`org.jetbrains.compose.material:material-icons-extended`, version 1.7.3).

- Copyright (c) Google LLC and JetBrains s.r.o.
- License: Apache License, Version 2.0 (see [Apache-2.0.txt](Apache-2.0.txt)).

### IBM Plex Sans (`shared/src/commonMain/composeResources/font/ibm_plex_sans.ttf`)

- Copyright (c) 2017 IBM Corp.
- License: SIL Open Font License, Version 1.1 (OFL-1.1).

## Core & Runtime Dependencies

Key runtime dependencies include:

- **Compose Multiplatform / AndroidX / Kotlin stdlib / Coroutines / JNA / rustls-platform-verifier / aws-lc-sys**: Apache-2.0 (and ISC/OpenSSL dual-licensed crypto primitives where applicable).
- **UniFFI (`uniffi`, `uniffi_core`, `uniffi_macros`)**: MPL-2.0.
- **rSocialbox (`https://github.com/nosial/rSocialbox.git`)**: currently declares `GPL-2.0-only` in its `Cargo.toml`.

## Known License Tension Before F-Droid / Public Binary Distribution

Before submitting binary builds to F-Droid or distributing combined binaries publicly, upstream `rSocialbox`'s license must be reconciled with the rest of the dependency graph:

- `rSocialbox` currently declares `GPL-2.0-only`.
- Several mandatory dependencies linked into the same binary — including `aws-lc-sys` / `ring`, `rustls-platform-verifier`, Compose Multiplatform, AndroidX, and JNA — are licensed under `Apache-2.0`, and `uniffi` is licensed under `MPL-2.0`.
- The Free Software Foundation treats `Apache-2.0` (and `MPL-2.0` without a secondary license exception) as incompatible with `GPL-2.0-only` (whereas `Apache-2.0` is compatible with `GPL-3.0-or-later`, and `MIT` / `Apache-2.0` dual-licensing is compatible with the entire stack).

**Action required from upstream (`nosial/rSocialbox`) before F-Droid submission:** either relicense/dual-license `rSocialbox` (for example `MIT OR Apache-2.0` matching `SocialDesktop`, or `GPL-3.0-or-later` / `Apache-2.0` compatible terms), or document an explicit upstream linking exception. SocialApp itself uses MIT so it remains compatible regardless of which FOSS license direction `rSocialbox` adopts.
