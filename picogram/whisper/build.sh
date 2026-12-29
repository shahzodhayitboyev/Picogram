#!/usr/bin/env bash
# libpicowhisper.so ni Telegram'ning native yig'ilishidan alohida yig'adi (repo ildizidan ishga tushiriladi).
set -euo pipefail
NDK="$ANDROID_HOME/ndk/27.2.12479018"
CMAKE_BIN="$ANDROID_HOME/cmake/3.22.1/bin"
SRC_DIR="${RUNNER_TEMP:-/tmp}/whisper.cpp"
[ -d "$SRC_DIR" ] || git clone --depth 1 --branch v1.8.4 https://github.com/ggml-org/whisper.cpp "$SRC_DIR"
for ABI in armeabi-v7a arm64-v8a; do
  OUT="${RUNNER_TEMP:-/tmp}/picowhisper-$ABI"
  "$CMAKE_BIN/cmake" -S picogram/whisper -B "$OUT" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="$CMAKE_BIN/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-23 \
    -DCMAKE_BUILD_TYPE=Release -DWHISPER_DIR="$SRC_DIR"
  "$CMAKE_BIN/cmake" --build "$OUT" --target picowhisper
  mkdir -p "TMessagesProj_App/src/picogramJni/$ABI"
  cp "$OUT/libpicowhisper.so" "TMessagesProj_App/src/picogramJni/$ABI/"
done
