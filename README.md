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

Gradle invokes `cargo-ndk` during `:androidApp:preBuild` to compile `libsocialapp_core.so` for `arm64-v8a` (16 KB page aligned) and packages it alongside JNA and the `rustls-platform-verifier` Android component:

```sh
./gradlew :androidApp:assembleRelease
```

CI builds an unsigned release and publishes a separate debug APK (`net.nosial.socialapp.debug`) for testing. To install that build locally, run `./gradlew :androidApp:installDebug`.

Without signing credentials, the release output is `androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk`. For a signed build on a trusted machine, set `SOCIALAPP_KEYSTORE` and `SOCIALAPP_KEYSTORE_PASSWORD` (alias `socialapp`, overridden by `SOCIALAPP_KEY_ALIAS`). Verify the signer against the known release certificate before distribution.

### Tests

```sh
./gradlew :shared:jvmTest -PdesktopOnly=true
```

### Regenerating UniFFI bindings

After changing `rust/src/lib.rs`:

```sh
cargo build --manifest-path rust/Cargo.toml --lib
cargo run --manifest-path rust/Cargo.toml --bin uniffi-bindgen -- \
  generate --library rust/target/debug/libsocialapp_core.so \
  --language kotlin --out-dir shared/src/jvmCommonMain/kotlin
```
