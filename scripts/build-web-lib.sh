#!/usr/bin/env bash
# Builds libmarauders_ffi.so, the Rust core of the web tools, for arm64 Android and copies it to app/src/live/jniLibs.
# Source: the git submodule third_party/marauders-scrape, at the commit this repository pins. Nothing is downloaded except
# the Rust crates named in that repository's Cargo.lock (--locked refuses to change them).
#
# Needs: git submodule (git submodule update --init), rustup with the toolchain named in the submodule's rust-toolchain.toml and
# the aarch64-linux-android target, cargo-ndk, and Android NDK 28.2.13676358.
# Run:   ANDROID_SDK=~/Library/Android/sdk scripts/build-web-lib.sh
set -euo pipefail

NDK_VERSION=28.2.13676358
API=33
HERE=$(cd "$(dirname "$0")/.." && pwd)
SDK=${ANDROID_SDK:-$HOME/Library/Android/sdk}
export ANDROID_NDK_HOME=$SDK/ndk/$NDK_VERSION
[ -d "$ANDROID_NDK_HOME" ] || { echo "NDK $NDK_VERSION not found in $SDK"; exit 1; }
SRC=$HERE/third_party/marauders-scrape
[ -f "$SRC/Cargo.lock" ] || { echo "Run: git submodule update --init"; exit 1; }
case "$(uname -s)" in Darwin) HOST=darwin-x86_64 ;; *) HOST=linux-x86_64 ;; esac
STRIP=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST/bin/llvm-strip
READELF=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST/bin/llvm-readelf

OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
# The soname makes the bridge (libaura_web.so) name this library as "libmarauders_ffi.so", not by its path on the build machine.
(cd "$SRC" && RUSTFLAGS="-C link-arg=-Wl,-soname,libmarauders_ffi.so" cargo ndk -t arm64-v8a -P "$API" -o "$OUT" build --release --locked -p marauders-ffi)
LIB=$OUT/arm64-v8a/libmarauders_ffi.so
"$STRIP" --strip-unneeded "$LIB"

# Pages of 16 KB (Android 15, Google Play): every LOAD segment must be aligned to 0x4000 or more.
for align in $("$READELF" -lW "$LIB" | awk '/LOAD/ { print $NF }'); do
  [ $((align)) -ge 16384 ] || { echo "A segment is not 16 KB aligned ($align)"; exit 1; }
done
"$READELF" -d "$LIB" | grep -q 'SONAME.*libmarauders_ffi.so' || { echo "soname missing"; exit 1; }
# The library must not ask for more than the C library: no OpenSSL, no Java.
if "$READELF" -d "$LIB" | grep NEEDED | grep -vE 'lib(c|m|dl)\.so'; then echo "Unexpected dependency"; exit 1; fi

mkdir -p "$HERE/app/src/live/jniLibs/arm64-v8a"
cp "$LIB" "$HERE/app/src/live/jniLibs/arm64-v8a/libmarauders_ffi.so"
echo "submodule commit: $(git -C "$SRC" rev-parse HEAD)"
shasum -a 256 "$HERE/app/src/live/jniLibs/arm64-v8a/libmarauders_ffi.so"
