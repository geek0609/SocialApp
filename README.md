# SocialApp

Compose Multiplatform client for Socialbox, backed by `rSocialbox` over UniFFI.

## Targets

- **Android** (`:androidApp`, `net.nosial.socialapp`) — primary target, native Jetpack Compose + Material 3 (`arm64-v8a`).
- **Desktop** (`:desktopApp`, Windows / Linux / macOS) — shared Compose Multiplatform UI with adaptive resizable two-pane layout.
- **Rust core** (`rust/`, `socialapp_core`) — thin UniFFI wrapper around `rSocialbox`.

## Local development

### Prerequisites

- JDK 21+
- Rust toolchain + `capnp` (Cap'n Proto compiler, required to build `rSocialbox`)
- For Android APKs (`:androidApp:assembleRelease`):
  - Android SDK (`ANDROID_HOME`) with platform 37.2 / build-tools 36+ and Android NDK (`ANDROID_NDK_HOME`)
  - `rustup target add aarch64-linux-android`
  - `cargo install cargo-ndk --locked`

### Desktop

Build the Rust library and run the desktop client:

```sh
cargo build --manifest-path rust/Cargo.toml --lib --release --locked
# Copy the built native library into desktopApp/src/jvmMain/resources/<platform>/
./gradlew :desktopApp:run -PdesktopOnly=true
```

### Android APK

Gradle invokes `cargo-ndk` during `:androidApp:preBuild` to compile `libsocialapp_core.so` for `arm64-v8a` by default (16 KB page aligned) and packages it alongside JNA and the `rustls-platform-verifier` Android component with R8 code and resource shrinking enabled:

```sh
./gradlew :androidApp:assembleRelease
```

To build additional ABIs or per-ABI split APKs (for example `armeabi-v7a` or `x86_64` emulators):

```sh
./gradlew :androidApp:assembleDebug -PandroidAbis=arm64-v8a,x86_64
./gradlew :androidApp:assembleRelease -PandroidAbis=arm64-v8a,armeabi-v7a -PandroidAbiSplits=true
```

The Build workflow packages Windows, Linux and macOS. Extract the Linux or macOS tar archive after downloading the workflow artifact to preserve executable permissions.

Gradle produces an unsigned Android ARM64 release and a separate debug build. On the public repository, owner-triggered builds of `dev` sign the release on a fresh runner. Only the signing step receives the keystore and password. It checks the unsigned APK against the build job digest, then checks the release certificate, application ID, native libraries and alignment. Download `socialapp-android-signed` for installation. The one-day `android-signing-input` artifact is unsigned.

For manual signing, record the unsigned APK digest from the reviewed run as `APPROVED_SHA256`. On a separate trusted signing host use a reviewed copy of the signing tool. Set `ANDROID_HOME`, `SOCIALAPP_KEYSTORE`, `SOCIALAPP_KEYSTORE_PASSWORD` and `SOCIALAPP_CERT_SHA256` from the independently recorded certificate fingerprint. The key alias defaults to `socialapp` and can be overridden with `SOCIALAPP_KEY_ALIAS`. The verifier uses Android build tools 36.0.0 by default (`ANDROID_BUILD_TOOLS` overrides it).

```sh
python3 tools/android_release.py androidApp-release-unsigned.apk --approved-sha256 "$APPROVED_SHA256" --sign-to SocialApp.apk
python3 tools/android_release.py SocialApp.apk
```

Verification alone needs only the SDK and the pinned fingerprint. The signing command writes a new file only after checking the signature, package, native libraries and alignment.

### Tests

```sh
./gradlew :shared:jvmTest -PdesktopOnly=true
```

The live suite creates disposable accounts and exercises administrator operations. Use isolated fixtures with both test domains. For delivery tests, run a separate loopback-only coffee.com fixture with the Socialbox test plugin enabled, registration challenges disabled and host sign-in enabled. Point the report DNS file at that fixture and store its disposable host key as a single line in a restricted file outside the checkout. Never use production keys. Required mode checks all three fixture paths and bypasses test caching.

```sh
cargo build --manifest-path rust/Cargo.toml --release --lib --locked
SOCIALBOX_E2E_DNS_MOCKS=/absolute/path/to/dns-mocks.txt \
SOCIALBOX_REPORT_TEST_DNS=/absolute/path/to/report-dns.txt \
SOCIALBOX_REPORT_TEST_KEY_FILE=/absolute/path/to/disposable-key \
  ./gradlew :shared:jvmTest -PdesktopOnly=true -PrequireLiveTests=true
```

### Backups

Choose **History archives & backups → Export full backup** to save a passphrase-protected `.sbbackup` file. It includes the current session, local history and files embedded in the archives. Keep your account key and recovery material separately. Remote-only files and device settings are outside the backup.

On a fresh installation, use **Sign in → Restore backup** while the session is still valid. If the session has expired or been revoked, sign in separately and use **Restore history** on the same account. Imports keep existing records. If a write fails, free space and retry the merge.

**Export for SocialDesktop** creates a `.sbxa` with the account key and local archives. Select the matching `.sbkey` and choose a strong archive passphrase. Treat this file like your private account key. Open it with **Restore backup** for a new sign-in or **Restore history** to merge records. The desktop format is limited to 32 MB here because its codec holds the complete bundle in memory.

### Regenerating UniFFI bindings

After changing the Rust interface:

```sh
cd rust
cargo build --lib --release --locked
cargo run --bin uniffi-bindgen --features bindgen --release --locked -- \
  generate --library target/release/libsocialapp_core.rlib \
  --language kotlin --no-format --out-dir ../shared/src/jvmCommonMain/kotlin
```

### Licensing & F-Droid readiness

SocialApp is licensed under the MIT License ([LICENSE](LICENSE)); embedded third-party notices and the upstream `rSocialbox` license note are documented in [LICENSES/THIRD_PARTY_NOTICES.md](LICENSES/THIRD_PARTY_NOTICES.md). Run `python3 tools/check_fdroid_readiness.py` and `cargo deny check --manifest-path rust/Cargo.toml` to verify metadata, dependency policies, and release APK properties.
