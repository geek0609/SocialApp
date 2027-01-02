"""Sign an unsigned SocialApp APK on a trusted host or check an existing release."""

import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile


def tool(name, *args):
    sdk = Path(os.environ["ANDROID_HOME"])
    version = os.environ.get("ANDROID_BUILD_TOOLS", "36.0.0")
    executable = sdk / "build-tools" / version / name
    if os.name == "nt":
        executable = executable.with_suffix(".bat" if name == "apksigner" else ".exe")
    return subprocess.run(
        [executable, *args], check=True, stdout=subprocess.PIPE, text=True,
    ).stdout


def check_package(apk):
    info = tool("aapt2", "dump", "badging", apk)
    if not re.search(r"^package: name='net\.nosial\.socialapp' ", info, re.M):
        raise ValueError("Unexpected Android package")
    if "application-debuggable" in info:
        raise ValueError("Refusing a debuggable application")
    with ZipFile(apk) as archive:
        files = archive.namelist()
        if len(files) != len(set(files)):
            raise ValueError("Duplicate APK entries")
        for library in ("libsocialapp_core.so", "libjnidispatch.so"):
            if f"lib/arm64-v8a/{library}" not in files:
                raise ValueError(f"Missing native library {library}")
        if any(name.startswith("lib/") and not name.startswith("lib/arm64-v8a/") for name in files):
            raise ValueError("Unexpected Android ABI")
    tool("zipalign", "-c", "-P", "16", "4", apk)


def verify(apk, expected):
    certificates = tool("apksigner", "verify", "--print-certs", apk)
    if re.search(r"certificate DN:.*Android Debug", certificates, re.I):
        raise ValueError("Refusing an Android debug certificate")
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)$", certificates, re.M | re.I)
    if [digest.lower() for digest in digests] != [expected]:
        raise ValueError("Release signer does not match the pinned certificate")
    check_package(apk)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--sign-to", type=Path, help="Sign to a new path and verify before publishing the file")
    parser.add_argument("--approved-sha256", help="Reviewed SHA-256 of the unsigned release APK")
    args = parser.parse_args()
    if args.approved_sha256 and not args.sign_to:
        parser.error("--approved-sha256 requires --sign-to")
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
            check_package(source)
            staged = Path(directory) / "signed.apk"
            tool(
                "apksigner", "sign", "--ks", os.environ["SOCIALAPP_KEYSTORE"],
                "--ks-key-alias", os.environ.get("SOCIALAPP_KEY_ALIAS") or "socialapp",
                "--ks-pass", "env:SOCIALAPP_KEYSTORE_PASSWORD",
                "--key-pass", "env:SOCIALAPP_KEYSTORE_PASSWORD",
                "--out", staged, source,
            )
            verify(staged, pin)
            try:
                os.link(staged, destination)
            except OSError:
                if destination.exists():
                    raise ValueError("Choose a new output filename")
                os.replace(staged, destination)
    else:
        verify(apk, pin)
    print(f"Verified SocialApp ARM64 release with certificate SHA-256 {pin}")


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError, subprocess.CalledProcessError) as exc:
        sys.exit(f"Release check failed ({exc})")
