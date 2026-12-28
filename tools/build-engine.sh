#!/usr/bin/env bash
# llama.cpp sunucusunu Android için derler ve app/src/main/jniLibs altına koyar.
# Kullanım: ANDROID_HOME=... tools/build-engine.sh [arm64-v8a|x86_64]
set -euo pipefail

ABI="${1:-arm64-v8a}"
COMMIT=e87e6459b5c1c7cb0e4262b47b70b84c98eb032c
NDK="$ANDROID_HOME/ndk/27.2.12479018"
CMAKE="$ANDROID_HOME/cmake/3.31.6/bin"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${ENGINE_WORK_DIR:-$ROOT/build/engine}"
SRC="${LLAMA_CPP_DIR:-$WORK/llama.cpp}"
OUT="$ROOT/app/src/main/jniLibs/$ABI"

if [ ! -d "$SRC/.git" ]; then
    git init -q "$SRC"
    git -C "$SRC" fetch -q --depth 1 https://github.com/ggml-org/llama.cpp "$COMMIT"
    git -C "$SRC" checkout -q FETCH_HEAD
fi

# CPU_ALL_VARIANTS: her işlemci nesli için ayrı kitaplık; uygunu telefonda açılışta seçilir.
"$CMAKE/cmake" -S "$SRC" -B "$WORK/$ABI" -G Ninja -DCMAKE_MAKE_PROGRAM="$CMAKE/ninja" \
    -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared \
    -DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 -DCMAKE_EXE_LINKER_FLAGS=-Wl,-z,max-page-size=16384 \
    -DBUILD_SHARED_LIBS=ON -DGGML_BACKEND_DL=ON -DGGML_CPU_ALL_VARIANTS=ON -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF \
    -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_APP=OFF -DLLAMA_OPENSSL=OFF \
    -DLLAMA_BUILD_UI=OFF -DLLAMA_USE_PREBUILT_UI=OFF
"$CMAKE/cmake" --build "$WORK/$ABI" --target llama-server -j "$(nproc)"

rm -rf "$OUT" && mkdir -p "$OUT"
cp "$WORK/$ABI"/bin/*.so "$OUT/"
# Android yalnızca lib*.so adlı dosyaları çalıştırılabilir klasöre açar.
cp "$WORK/$ABI/bin/llama-server" "$OUT/libllama-server.so"
case "$ABI" in arm64-v8a) TRIPLE=aarch64-linux-android ;; x86_64) TRIPLE=x86_64-linux-android ;; esac
cp "$NDK"/toolchains/llvm/prebuilt/*/sysroot/usr/lib/$TRIPLE/libc++_shared.so "$OUT/"
"$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip --strip-unneeded "$OUT"/*.so
