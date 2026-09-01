#!/usr/bin/env bash
# Build Merman's canonical Android JNI slices for the Compose Multiplatform library.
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
EXPECTED_ARTIFACT_PROFILE="compose-android-native"
MERMAN_ARTIFACT_PROFILE="${MERMAN_ARTIFACT_PROFILE:-$EXPECTED_ARTIFACT_PROFILE}"
export MERMAN_ARTIFACT_PROFILE

if [[ "$MERMAN_ARTIFACT_PROFILE" != "$EXPECTED_ARTIFACT_PROFILE" ]]; then
    echo "Error: Android must use MERMAN_ARTIFACT_PROFILE=$EXPECTED_ARTIFACT_PROFILE" >&2
    exit 2
fi

if [[ ! -f "$MERMAN_ROOT/Cargo.toml" ]]; then
    echo "Error: Merman submodule is not initialized at $MERMAN_ROOT" >&2
    echo "Run: git submodule update --init --recursive" >&2
    exit 1
fi

if ! command -v python3 >/dev/null 2>&1; then
    echo "Error: python3 is required" >&2
    exit 1
fi

recipe_field() {
    python3 "$MERMAN_ROOT/scripts/artifact_profile_recipe.py" \
        "$MERMAN_ARTIFACT_PROFILE" --field "$1"
}

assert_recipe_field() {
    local field="$1" expected="$2" actual
    actual="$(recipe_field "$field")"
    if [[ "$actual" != "$expected" ]]; then
        echo "Error: $MERMAN_ARTIFACT_PROFILE field '$field' is '$actual'; expected '$expected'" >&2
        exit 1
    fi
}

assert_recipe_field package "merman-android-jni"
assert_recipe_field profile "native-distribution"
assert_recipe_field default-features "false"
assert_recipe_field target "merman_android_jni"
assert_recipe_field target-kinds "cdylib"
assert_recipe_field crate-types "cdylib"
assert_recipe_field features "analysis,ascii,layout-cytoscape,layout-elk,math,scene"
assert_recipe_field triples "aarch64-linux-android,x86_64-linux-android"

if [[ "${MERMAN_CHECK_RECIPE_ONLY:-false}" == "true" ]]; then
    echo "Validated Merman artifact profile: $MERMAN_ARTIFACT_PROFILE"
    exit 0
fi

for tool in cargo rustup; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: required tool not found: $tool" >&2
        exit 1
    fi
done

ANDROID_TARGETS=(
    aarch64-linux-android
    x86_64-linux-android
)

abi_for() {
    case "$1" in
        aarch64-linux-android) echo "arm64-v8a" ;;
        x86_64-linux-android) echo "x86_64" ;;
        *) echo "Error: unsupported Android target: $1" >&2; exit 1 ;;
    esac
}

echo "==> Building $MERMAN_ARTIFACT_PROFILE from $MERMAN_ROOT"
python3 "$MERMAN_ROOT/platforms/android/build-android.py" \
    --artifact-profile "$MERMAN_ARTIFACT_PROFILE" \
    --targets "${ANDROID_TARGETS[@]}" \
    "$@"

CARGO_PROFILE="$(recipe_field profile)"
LIBRARY_TARGET="$(recipe_field target)"
LIBRARY_FILE="lib${LIBRARY_TARGET//-/_}.so"

for rust_target in "${ANDROID_TARGETS[@]}"; do
    abi="$(abi_for "$rust_target")"
    source_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/$LIBRARY_FILE"
    destination="$JNILIBS/$abi"
    if [[ ! -f "$source_file" ]]; then
        echo "Error: expected Android artifact not found: $source_file" >&2
        exit 1
    fi
    mkdir -p "$destination"
    cp "$source_file" "$destination/$LIBRARY_FILE"
    echo "    $rust_target -> $destination/$LIBRARY_FILE"
done

echo "==> Android libraries copied to $JNILIBS"
