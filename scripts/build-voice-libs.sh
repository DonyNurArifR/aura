#!/usr/bin/env bash
# Builds the two native libraries behind AURA's voice (speech to text and text to speech) from source, then refuses to
# continue if either contains network or telemetry code. Output: $OUT/libonnxruntime.so and $OUT/libsherpa-onnx-jni.so.
#
# Why not download them: the prebuilt ONNX Runtime for Android (Microsoft's and the one sherpa-onnx uses) contains Microsoft's
# 1DS telemetry client (HTTP client, offline storage, flush code). Building from the tagged source with telemetry off removes it.
#
# Needs: Android NDK 28.2.13676358, Android SDK, cmake, git, Python 3.10 or newer (ONNX Runtime's build script uses `match`).
# Reproducing the committed hashes needs the same absolute work directory as the original build, because source paths
# end up inside the libraries and change their layout: see docs/VOICE_SECURITY_AUDIT.md, "Reproducible build".
# Run:   ANDROID_SDK=~/Library/Android/sdk PYTHON=/opt/homebrew/bin/python3.12 scripts/build-voice-libs.sh /some/empty/dir
set -euo pipefail

ORT_TAG=v1.32.0
ORT_COMMIT=fab30a46491a40f5e4c968b80e8a59acbbb91b53
SHERPA_COMMIT=9992167630b02e43effa8f925330d575740372f9
NDK_VERSION=28.2.13676358
API=33

WORK=${1:?usage: build-voice-libs.sh <empty work dir>}
SDK=${ANDROID_SDK:-$HOME/Library/Android/sdk}
PY=${PYTHON:-python3}
NDK=$SDK/ndk/$NDK_VERSION
case "$(uname -s)" in Darwin) HOST=darwin-x86_64 ;; *) HOST=linux-x86_64 ;; esac
BIN=$NDK/toolchains/llvm/prebuilt/$HOST/bin
[ -d "$NDK" ] || { echo "NDK $NDK_VERSION not found in $SDK"; exit 1; }
mkdir -p "$WORK" && cd "$WORK"
[ -z "$(ls -A .)" ] || { echo "work dir must be empty"; exit 1; }

git clone --quiet --depth 1 --branch "$ORT_TAG" https://github.com/microsoft/onnxruntime.git ort-src
[ "$(git -C ort-src rev-parse HEAD)" = "$ORT_COMMIT" ] || { echo "ONNX Runtime tag moved"; exit 1; }
git clone --quiet --depth 1 https://github.com/k2-fsa/sherpa-onnx.git src
git -C src fetch --quiet --depth 1 origin "$SHERPA_COMMIT"
git -C src checkout --quiet "$SHERPA_COMMIT"

# build.py turns telemetry ON by default; the later define wins. SVE and KleidiAI are off because their kernels crashed
# (illegal instruction) on a CPU that advertises SME2.
"$PY" ort-src/tools/ci_build/build.py --build_dir ort-build --config Release --android \
  --android_sdk_path "$SDK" --android_ndk_path "$NDK" --android_abi arm64-v8a --android_api $API \
  --build_shared_lib --parallel --skip_tests --compile_no_warning_as_error \
  --cmake_extra_defines onnxruntime_USE_TELEMETRY=OFF onnxruntime_USE_KLEIDIAI=OFF onnxruntime_USE_SVE=OFF
mkdir -p ortlib && cp ort-build/Release/libonnxruntime.so ortlib/

(
  cd src
  export ANDROID_NDK=$NDK SHERPA_ONNXRUNTIME_LIB_DIR=$WORK/ortlib
  export SHERPA_ONNXRUNTIME_INCLUDE_DIR=$WORK/ort-src/include/onnxruntime/core/session
  export SHERPA_ONNX_ENABLE_SPEAKER_DIARIZATION=OFF SHERPA_ONNX_ANDROID_PLATFORM=android-$API
  bash build-android-arm64-v8a.sh
)

OUT=$WORK/out; mkdir -p "$OUT"
cp ortlib/libonnxruntime.so src/build-android-arm64-v8a/install/lib/libsherpa-onnx-jni.so "$OUT/"

fail=0
for so in "$OUT"/*.so; do
  if strings -n 6 "$so" | grep -qiE "TelemetrySystem|ORT_DISABLE_TELEMETRY|Microsoft12Applications"; then echo "FAIL telemetry code in $so"; fail=1; fi
  if "$BIN/llvm-nm" -D --undefined-only "$so" | grep -qiE " (socket|connect|getaddrinfo|gethostbyname|sendto|recvfrom|dlopen|execve|execv|system|popen|fork|posix_spawn)$"; then
    echo "FAIL network or process symbol imported by $so"; fail=1; fi
  "$BIN/llvm-readelf" -lW "$so" | grep LOAD | grep -q "0x4000$" || { echo "FAIL not 16 KB aligned: $so"; fail=1; }
done
[ $fail = 0 ] || exit 1
echo "OK. SHA-256:"; shasum -a 256 "$OUT"/*.so
