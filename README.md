# SocialApp

Compose Multiplatform client for Socialbox, backed by `rSocialbox` over UniFFI.

## Targets

- **Android** (`:androidApp`, `org.socialbox.socialapp`) — primary target, native Jetpack Compose + Material 3.
- **Desktop** (`:desktopApp`, Windows / Linux / macOS) — shared Compose Multiplatform UI with adaptive resizable two-pane layout.
- **Rust core** (`rust/`, `socialapp_core`) — thin UniFFI wrapper around `rSocialbox`.

## Local development

Build the Rust library and run the desktop client:

```sh
cargo build --manifest-path rust/Cargo.toml --release --locked
# Copy the built native library into desktopApp/src/jvmMain/resources/<platform>/
./gradlew :desktopApp:run -PdesktopOnly=true
```

Run tests:

```sh
./gradlew :shared:jvmTest -PdesktopOnly=true
```

Regenerate Kotlin UniFFI bindings after changing `rust/src/lib.rs`:

```sh
cargo build --manifest-path rust/Cargo.toml --lib
cargo run --manifest-path rust/Cargo.toml --bin uniffi-bindgen -- \
  generate --library rust/target/debug/libsocialapp_core.so \
  --language kotlin --out-dir shared/src/jvmCommonMain/kotlin
```
