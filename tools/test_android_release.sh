#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export SOCIALAPP_KEY_ALIAS=socialapp
apk=androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk
debug=androidApp/build/outputs/apk/debug/androidApp-debug.apk
test -s "$apk"
test -s "$debug"
tmp=$(mktemp -d "$PWD/check-release.XXXXXXXX")
trap 'rm -f "$tmp/test.p12" "$tmp/signed.apk" "$tmp/debug.p12" "$tmp/debug.apk" "$tmp/failed.apk";rmdir "$tmp"' EXIT
export SOCIALAPP_KEYSTORE_PASSWORD="$(openssl rand -hex 30)"
make_cert() {
  export SOCIALAPP_KEYSTORE="$tmp/$1.p12"
  keytool -genkeypair -alias socialapp -keystore "$SOCIALAPP_KEYSTORE" -storepass:env SOCIALAPP_KEYSTORE_PASSWORD -keyalg RSA -keysize 2048 -validity 2 -dname "CN=$2" >/dev/null 2>&1
  export SOCIALAPP_CERT_SHA256=$(keytool -exportcert -alias socialapp -keystore "$SOCIALAPP_KEYSTORE" -storepass:env SOCIALAPP_KEYSTORE_PASSWORD |sha256sum |cut -d' ' -f1)
}
make_cert test Verification
digest=$(sha256sum "$apk"|cut -d" " -f1)
if python3 tools/android_release.py "$apk" --sign-to "$tmp/failed.apk";then exit 1;fi
if python3 tools/android_release.py "$apk" --approved-sha256 "$(printf "%064d" 0)" --sign-to "$tmp/failed.apk";then exit 1;fi
test ! -e "$tmp/failed.apk"
python3 tools/android_release.py "$apk" --approved-sha256 "$digest" --sign-to "$tmp/signed.apk"
python3 tools/android_release.py "$tmp/signed.apk"
if SOCIALAPP_CERT_SHA256=$(printf "%064d" 0) python3 tools/android_release.py "$tmp/signed.apk";then exit 1;fi
if python3 tools/android_release.py "$debug";then exit 1;fi
if python3 tools/android_release.py "$apk";then exit 1;fi
make_cert debug "Android Debug"
if python3 tools/android_release.py "$apk" --approved-sha256 "$digest" --sign-to "$tmp/failed.apk";then exit 1;fi
test ! -e "$tmp/failed.apk"
echo "All signing checks passed"
