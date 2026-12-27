#!/usr/bin/env bash
# Builds the marauders library for this computer and runs the native web bridge tests (app/src/main/cpp/test). No phone, no network.
set -euo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
SRC=$HERE/third_party/marauders-scrape
(cd "$SRC" && cargo build --release --locked -p marauders-ffi)
LIBDIR=$SRC/target/release
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
${CXX:-c++} -std=c++17 -Wall -Wextra -I"$SRC/crates/marauders-ffi/include" \
  "$HERE/app/src/main/cpp/aura_web.cpp" "$HERE/app/src/main/cpp/test/bridge_test.cpp" -L"$LIBDIR" -lmarauders_ffi -o "$OUT/bridge_test"
case "$(uname -s)" in Darwin) export DYLD_LIBRARY_PATH=$LIBDIR ;; *) export LD_LIBRARY_PATH=$LIBDIR ;; esac
"$OUT/bridge_test"
