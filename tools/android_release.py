"""Sign an unsigned SocialApp APK on a trusted host or check an existing release."""

import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

APK_SIG_BLOCK_MAGIC = b"APK Sig Block 42"
DEPENDENCY_INFO_BLOCK_ID = 0x504B4453


def tool(name, *args):
    sdk = Path(os.environ["ANDROID_HOME"])
    version = os.environ.get("ANDROID_BUILD_TOOLS", "36.0.0")
    executable = sdk / "build-tools" / version / name
    if os.name == "nt":
        executable = executable.with_suffix(".bat" if name == "apksigner" else ".exe")
    return subprocess.run(
        [executable, *args], check=True, stdout=subprocess.PIPE, text=True,
    ).stdout


def has_dependency_info_block(apk: Path) -> bool:
    """Return True if the APK Signing Block contains AGP's encrypted DependencyInfoBlock."""
    data = apk.read_bytes()
    eocd = data.rfind(b"PK\x05\x06")
    if eocd < 0 or eocd + 22 > len(data):
        raise ValueError("Missing ZIP end-of-central-directory record")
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


def parse_abis(raw: str) -> list[str]:
    abis = [part.strip() for part in raw.split(",") if part.strip()]
    if not abis:
        raise ValueError("Expected at least one Android ABI")
    return abis


def check_package(apk: Path, abis: list[str]):
    info = tool("aapt2", "dump", "badging", apk)
    if not re.search(r"^package: name='net\.nosial\.socialapp' ", info, re.M):
        raise ValueError("Unexpected Android package")
    if "application-debuggable" in info:
        raise ValueError("Refusing a debuggable application")
    if has_dependency_info_block(apk):
        raise ValueError("APK contains a Google Play DependencyInfoBlock")
    expected_prefixes = tuple(f"lib/{abi}/" for abi in abis)
    with ZipFile(apk) as archive:
        files = archive.namelist()
        if len(files) != len(set(files)):
            raise ValueError("Duplicate APK entries")
        for abi in abis:
            for library in ("libsocialapp_core.so", "libjnidispatch.so"):
                if f"lib/{abi}/{library}" not in files:
                    raise ValueError(f"Missing native library {library} for {abi}")
        if any(name.startswith("lib/") and not name.startswith(expected_prefixes) for name in files):
            raise ValueError("Unexpected Android ABI")
    tool("zipalign", "-c", "-P", "16", "4", apk)


def verify(apk: Path, expected: str, abis: list[str]):
    certificates = tool("apksigner", "verify", "--print-certs", apk)
    if re.search(r"certificate DN:.*Android Debug", certificates, re.I):
        raise ValueError("Refusing an Android debug certificate")
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)$", certificates, re.M | re.I)
    if [digest.lower() for digest in digests] != [expected]:
        raise ValueError("Release signer does not match the pinned certificate")
    check_package(apk, abis)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--sign-to", type=Path, help="Sign to a new path and verify before publishing the file")
    parser.add_argument("--approved-sha256", help="Reviewed SHA-256 of the unsigned release APK")
    parser.add_argument("--abi", default="arm64-v8a", help="Expected Android ABI(s), comma-separated (default: arm64-v8a)")
    args = parser.parse_args()
    if args.approved_sha256 and not args.sign_to:
        parser.error("--approved-sha256 requires --sign-to")
    abis = parse_abis(args.abi)
    pin = os.environ["SOCIALAPP_CERT_SHA256"].replace(":", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", pin):
        raise ValueError("Expected a SHA-256 certificate fingerprint")
    apk = args.apk.resolve(strict=True)
    if args.sign_to:
        approved = (args.approved_sha256 or "").lower()
        if not re.fullmatch(r"[0-9a-f]{64}", approved):
            raise ValueError("Signing requires --approved-sha256 from the reviewed build")
        destination = args.sign_to.resolve()
        if destination.exists():
            raise ValueError("Choose a new output filename")
        destination.parent.mkdir(parents=True, exist_ok=True)
        with TemporaryDirectory(dir=destination.parent) as directory:
            source = Path(directory) / "unsigned.apk"
            shutil.copyfile(apk, source)
            digest = hashlib.sha256()
            with source.open("rb") as stream:
                for block in iter(lambda: stream.read(1024 * 1024), b""):
                    digest.update(block)
            if digest.hexdigest() != approved:
                raise ValueError("Unsigned APK does not match the approved SHA-256")
            check_package(source, abis)
            staged = Path(directory) / "signed.apk"
            tool(
                "apksigner", "sign", "--ks", os.environ["SOCIALAPP_KEYSTORE"],
                "--ks-key-alias", os.environ.get("SOCIALAPP_KEY_ALIAS") or "socialapp",
                "--ks-pass", "env:SOCIALAPP_KEYSTORE_PASSWORD",
                "--key-pass", "env:SOCIALAPP_KEYSTORE_PASSWORD",
                "--out", staged, source,
            )
            verify(staged, pin, abis)
            try:
                os.link(staged, destination)
            except OSError:
                if destination.exists():
                    raise ValueError("Choose a new output filename")
                os.replace(staged, destination)
    else:
        verify(apk, pin, abis)
    abi_label = ",".join(abis)
    print(f"Verified SocialApp ({abi_label}) release with certificate SHA-256 {pin}")


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError, subprocess.CalledProcessError) as exc:
        sys.exit(f"Release check failed ({exc})")
