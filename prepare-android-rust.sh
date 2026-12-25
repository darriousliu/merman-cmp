#!/usr/bin/env bash
# Build Merman's rendering-focused Android JNI slices for Compose Multiplatform.
#
# Prerequisites:
#   - Android SDK with Merman's pinned NDK revision installed
#   - ANDROID_HOME/ANDROID_SDK_ROOT (or ANDROID_NDK_HOME) configured
#   - Rustup and the toolchain pinned by external/merman/rust-toolchain.toml
#
# Output:
#   library/src/androidMain/jniLibs/arm64-v8a/libmerman_android_jni.so
#   library/src/androidMain/jniLibs/x86_64/libmerman_android_jni.so

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
MERMAN_ROOT="$PROJECT_ROOT/external/merman"
JNILIBS="$PROJECT_ROOT/library/src/androidMain/jniLibs"
CARGO_PROFILE="native-distribution"
CARGO_FEATURES="all-diagrams,draw-list,layout-cytoscape,layout-dagre,layout-elk,layout-shoal,math,parity-svg,rough-svg,svg"
NDK_API="23"

if [[ ! -f "$MERMAN_ROOT/Cargo.toml" ]]; then
    echo "Error: Merman submodule is not initialized at $MERMAN_ROOT" >&2
    echo "Run: git submodule update --init --recursive" >&2
    exit 1
fi

for tool in python3 cargo rustup; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: required tool not found: $tool" >&2
        exit 1
    fi
done

PINNED_NDK_VERSION="$(python3 "$MERMAN_ROOT/platforms/android/build-android.py" --print-version ndk)"

resolve_ndk_home() {
    if [[ -n "${ANDROID_NDK_HOME:-}" ]]; then
        echo "$ANDROID_NDK_HOME"
        return
    fi
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -z "$sdk" ]]; then
        echo "Error: ANDROID_NDK_HOME or ANDROID_HOME/ANDROID_SDK_ROOT must be set" >&2
        exit 1
    fi
    echo "$sdk/ndk/$PINNED_NDK_VERSION"
}

NDK_HOME="$(resolve_ndk_home)"
if [[ ! -f "$NDK_HOME/source.properties" ]]; then
    echo "Error: Android NDK $PINNED_NDK_VERSION not found at $NDK_HOME" >&2
    exit 1
fi

case "$(uname -s)" in
    Darwin) NDK_HOST_TAG="darwin-x86_64" ;;
    Linux)  NDK_HOST_TAG="linux-x86_64" ;;
    *)      echo "Error: unsupported host OS for Android NDK: $(uname -s)" >&2; exit 1 ;;
esac

NDK_BIN="$NDK_HOME/toolchains/llvm/prebuilt/$NDK_HOST_TAG/bin"

ANDROID_TARGETS=(
    "aarch64-linux-android arm64-v8a aarch64-linux-android${NDK_API}-clang"
    "x86_64-linux-android  x86_64    x86_64-linux-android${NDK_API}-clang"
)

if [[ $# -gt 0 ]]; then
    FILTERED=()
    for requested in "$@"; do
        matched=0
        for entry in "${ANDROID_TARGETS[@]}"; do
            read -r rust_target abi _ <<< "$entry"
            if [[ "$requested" == "$rust_target" || "$requested" == "$abi" ]]; then
                FILTERED+=("$entry")
                matched=1
            fi
        done
        if [[ "$matched" -eq 0 ]]; then
            echo "Error: unsupported Android target '$requested'" >&2
            exit 1
        fi
    done
    ANDROID_TARGETS=("${FILTERED[@]}")
fi

LIBRARY_FILE="libmerman_android_jni.so"

echo "==> Building merman-android-jni ($CARGO_FEATURES) with NDK $PINNED_NDK_VERSION"
for entry in "${ANDROID_TARGETS[@]}"; do
    read -r rust_target abi clang_bin <<< "$entry"
    linker="$NDK_BIN/$clang_bin"
    if [[ ! -x "$linker" ]]; then
        echo "Error: Android NDK linker not found: $linker" >&2
        exit 1
    fi
    linker_var="CARGO_TARGET_$(printf '%s' "$rust_target" | tr '[:lower:]-' '[:upper:]_')_LINKER"

    echo "    -> $rust_target ($abi)"
    (
        cd "$MERMAN_ROOT"
        rustup target add "$rust_target"
        env "$linker_var=$linker" cargo build \
            --profile "$CARGO_PROFILE" \
            --package merman-android-jni \
            --lib \
            --manifest-path "$MERMAN_ROOT/crates/merman-android-jni/Cargo.toml" \
            --locked \
            --no-default-features \
            --features "$CARGO_FEATURES" \
            --target "$rust_target"
    )

    source_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/$LIBRARY_FILE"
    if [[ ! -f "$source_file" ]]; then
        echo "Error: expected Android artifact not found: $source_file" >&2
        exit 1
    fi

    python3 - "$MERMAN_ROOT" "$source_file" "$NDK_BIN/llvm-nm" "$rust_target" <<'PY'
import sys
from pathlib import Path
repo_root = Path(sys.argv[1])
artifact = Path(sys.argv[2])
llvm_nm = Path(sys.argv[3])
label = sys.argv[4]
sys.path.insert(0, str(repo_root / "scripts"))
from native_symbol_contract import (
    ANDROID_JNI_SYMBOL_CONTRACT,
    assert_symbol_contract,
    read_defined_dynamic_symbols,
)
symbols = read_defined_dynamic_symbols(artifact, llvm_nm)
assert_symbol_contract(symbols, ANDROID_JNI_SYMBOL_CONTRACT, label=f"merman-cmp {label}")
PY

    destination="$JNILIBS/$abi"
    mkdir -p "$destination"
    cp "$source_file" "$destination/$LIBRARY_FILE"
    echo "    $rust_target -> $destination/$LIBRARY_FILE"
done

echo "==> Android libraries copied to $JNILIBS"
