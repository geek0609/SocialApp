#!/usr/bin/env python3
"""Verify F-Droid metadata, licensing, build hygiene, version consistency, and optional APK properties."""

import argparse
from pathlib import Path
import re
import struct
import subprocess
import sys
from zipfile import ZipFile

APK_SIG_BLOCK_MAGIC = b"APK Sig Block 42"
DEPENDENCY_INFO_BLOCK_ID = 0x504B4453
DISALLOWED_BLOB_EXTS = {".so", ".dll", ".dylib", ".apk", ".aar", ".exe", ".msi", ".dmg", ".deb", ".jar"}
ALLOWED_TRACKED_BLOBS = {"gradle/wrapper/gradle-wrapper.jar"}


def fail(msg: str) -> None:
    print(f"F-Droid readiness check failed: {msg}", file=sys.stderr)
    sys.exit(1)


def read_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if not s or s.startswith("#") or "=" not in s:
            continue
        k, v = s.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def has_dependency_info_block(apk: Path) -> bool:
    data = apk.read_bytes()
    eocd = data.rfind(b"PK\x05\x06")
    if eocd < 0 or eocd + 22 > len(data):
        fail(f"{apk}: missing ZIP EOCD record")
    cd_offset = struct.unpack_from("<I", data, eocd + 16)[0]
    if cd_offset < 24 or data[cd_offset - 16:cd_offset] != APK_SIG_BLOCK_MAGIC:
        return False
    block_size = struct.unpack_from("<Q", data, cd_offset - 24)[0]
    block_start = cd_offset - block_size - 8
    if block_start < 0:
        return False
    pos = block_start + 8
    end = cd_offset - 24
    while pos + 12 <= end:
        pair_len = struct.unpack_from("<Q", data, pos)[0]
        pos += 8
        if pair_len < 4 or pos + pair_len > end:
            break
        block_id = struct.unpack_from("<I", data, pos)[0]
        if block_id == DEPENDENCY_INFO_BLOCK_ID:
            return True
        pos += pair_len
    return False


def check_repo(root: Path) -> None:
    # 1. Licenses and notices
    license_file = root / "LICENSE"
    if not license_file.is_file() or license_file.stat().st_size < 200:
        fail("Root LICENSE file is missing or unexpectedly short")
    notices = root / "LICENSES" / "THIRD_PARTY_NOTICES.md"
    if not notices.is_file() or "GPL-2.0-only" not in notices.read_text(encoding="utf-8"):
        fail("LICENSES/THIRD_PARTY_NOTICES.md must document upstream rSocialbox license tension")
    if not (root / "LICENSES" / "Apache-2.0.txt").is_file():
        fail("LICENSES/Apache-2.0.txt is missing")

    # 2. Rust cargo-deny, Cargo.lock, bindgen feature gate, and release profile
    deny_toml = root / "rust" / "deny.toml"
    if not deny_toml.is_file():
        fail("rust/deny.toml is missing")
    deny_text = deny_toml.read_text(encoding="utf-8")
    if "https://github.com/nosial/rSocialbox.git" not in deny_text:
        fail("rust/deny.toml must explicitly allow https://github.com/nosial/rSocialbox.git")
    if not (root / "rust" / "Cargo.lock").is_file():
        fail("rust/Cargo.lock is missing")

    cargo_toml = (root / "rust" / "Cargo.toml").read_text(encoding="utf-8")
    if 'bindgen = ["uniffi/cli"]' not in cargo_toml or 'required-features = ["bindgen"]' not in cargo_toml:
        fail("rust/Cargo.toml must gate uniffi/cli behind the bindgen feature")
    if 'lto = "thin"' not in cargo_toml or 'opt-level = "s"' not in cargo_toml:
        fail("rust/Cargo.toml [profile.release] must enable lto = \"thin\" and opt-level = \"s\"")
    if re.search(r'^\s*panic\s*=\s*"abort"', cargo_toml, re.M):
        fail("rust/Cargo.toml must not set panic = \"abort\" (UniFFI requires unwinding)")

    # 3. Android build configuration (no DependencyInfo, R8 enabled, keep.xml, no material-icons-extended)
    android_gradle = (root / "androidApp" / "build.gradle.kts").read_text(encoding="utf-8")
    for required in (
        "includeInApk = false",
        "includeInBundle = false",
        "isMinifyEnabled = true",
        "isShrinkResources = true",
    ):
        if required not in android_gradle:
            fail(f"androidApp/build.gradle.kts is missing `{required}`")
    keep_xml = root / "androidApp" / "src" / "main" / "res" / "raw" / "keep.xml"
    if not keep_xml.is_file() or "@drawable/ic_stat_socialapp" not in keep_xml.read_text(encoding="utf-8"):
        fail("androidApp/src/main/res/raw/keep.xml must preserve @drawable/ic_stat_socialapp")
    catalog = (root / "gradle" / "libs.versions.toml").read_text(encoding="utf-8")
    if "material-icons-extended" in catalog:
        fail("gradle/libs.versions.toml must not depend on material-icons-extended")

    # 4. Unified version consistency
    props = read_properties(root / "gradle.properties")
    version_name = props.get("socialapp.versionName", "")
    version_code = props.get("socialapp.versionCode", "")
    if not version_name or not version_code.isdigit():
        fail("gradle.properties must define socialapp.versionName and numeric socialapp.versionCode")
    m = re.search(r'^version\s*=\s*"([^"]+)"', cargo_toml, re.M)
    if not m or m.group(1) != version_name:
        fail(f"rust/Cargo.toml version ({m.group(1) if m else 'missing'}) != gradle.properties ({version_name})")

    # 5. Fastlane metadata limits
    meta = root / "fastlane" / "metadata" / "android" / "en-US"
    checks = [
        (meta / "title.txt", 30),
        (meta / "short_description.txt", 80),
        (meta / "full_description.txt", 4000),
        (meta / "changelogs" / f"{version_code}.txt", 500),
    ]
    for path, limit in checks:
        if not path.is_file():
            fail(f"Missing Fastlane metadata file: {path.relative_to(root)}")
        text = path.read_text(encoding="utf-8").strip()
        if not text:
            fail(f"Fastlane metadata file is empty: {path.relative_to(root)}")
        if len(text) > limit:
            fail(f"Fastlane metadata {path.relative_to(root)} exceeds {limit} chars ({len(text)})")

    # 6. No prebuilt binaries tracked in git
    if (root / ".git").exists():
        tracked = subprocess.run(
            ["git", "-C", str(root), "ls-files"],
            check=True,
            stdout=subprocess.PIPE,
            text=True,
        ).stdout.splitlines()
        bad = [
            f for f in tracked
            if Path(f).suffix.lower() in DISALLOWED_BLOB_EXTS and f not in ALLOWED_TRACKED_BLOBS
        ]
        if bad:
            fail(f"Prebuilt binary blobs tracked in git: {', '.join(bad)}")


def check_apk(apk: Path, abis: list[str]) -> None:
    if not apk.is_file():
        fail(f"APK not found: {apk}")
    if has_dependency_info_block(apk):
        fail(f"{apk} contains a Google Play DependencyInfoBlock (0x504b4453)")
    expected_prefixes = tuple(f"lib/{abi}/" for abi in abis)
    with ZipFile(apk) as zf:
        names = zf.namelist()
        for abi in abis:
            for lib in ("libsocialapp_core.so", "libjnidispatch.so"):
                if f"lib/{abi}/{lib}" not in names:
                    fail(f"{apk} missing lib/{abi}/{lib}")
        unexpected = [n for n in names if n.startswith("lib/") and not n.startswith(expected_prefixes)]
        if unexpected:
            fail(f"{apk} contains unexpected native libs: {unexpected[:5]}")
        dex_bytes = sum(zf.getinfo(n).file_size for n in names if n.endswith(".dex"))
        dex_comp = sum(zf.getinfo(n).compress_size for n in names if n.endswith(".dex"))
        so_bytes = sum(zf.getinfo(n).file_size for n in names if n.endswith("libsocialapp_core.so"))
        so_comp = sum(zf.getinfo(n).compress_size for n in names if n.endswith("libsocialapp_core.so"))
    print(
        f"APK metrics ({apk.name}): total={apk.stat().st_size / 1_048_576:.2f} MiB, "
        f"dex={dex_bytes / 1_048_576:.2f} MiB ({dex_comp / 1_048_576:.2f} MiB compressed), "
        f"libsocialapp_core.so={so_bytes / 1_048_576:.2f} MiB ({so_comp / 1_048_576:.2f} MiB compressed)",
    )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, help="Optional APK to inspect for F-Droid compliance and size metrics")
    parser.add_argument("--abi", default="arm64-v8a", help="Expected comma-separated Android ABI(s) for --apk")
    args = parser.parse_args()
    root = Path(__file__).resolve().parent.parent
    check_repo(root)
    if args.apk:
        abis = [a.strip() for a in args.abi.split(",") if a.strip()]
        check_apk(args.apk.resolve(), abis)
    print("F-Droid readiness checks passed.")


if __name__ == "__main__":
    main()
