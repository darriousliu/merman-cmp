#!/usr/bin/env bash
# Build Merman's canonical C ABI static libraries for Kotlin/Native cinterop.
#
# Output:
#   native/ios/ios_arm64/libmerman_ffi.a
#   native/ios/ios_simulator_arm64/libmerman_ffi.a

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
MERMAN_ROOT="$PROJECT_ROOT/external/merman"
OUT_DIR="$PROJECT_ROOT/native/ios"
EXPECTED_ARTIFACT_PROFILE="compose-ios-native"
MERMAN_ARTIFACT_PROFILE="${MERMAN_ARTIFACT_PROFILE:-$EXPECTED_ARTIFACT_PROFILE}"
export MERMAN_ARTIFACT_PROFILE

if [[ "$MERMAN_ARTIFACT_PROFILE" != "$EXPECTED_ARTIFACT_PROFILE" ]]; then
    echo "Error: iOS must use MERMAN_ARTIFACT_PROFILE=$EXPECTED_ARTIFACT_PROFILE" >&2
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

assert_recipe_field package "merman-ffi"
assert_recipe_field profile "native-distribution"
assert_recipe_field default-features "false"
assert_recipe_field target "merman_ffi"
assert_recipe_field target-kinds "cdylib,rlib,staticlib"
assert_recipe_field crate-types "cdylib,rlib,staticlib"
assert_recipe_field features "analysis,ascii,layout-cytoscape,layout-elk,math,scene"
assert_recipe_field triples "aarch64-apple-ios,aarch64-apple-ios-sim"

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

TARGETS=(
    "aarch64-apple-ios         ios_arm64"
    "aarch64-apple-ios-sim     ios_simulator_arm64"
)
CARGO_PROFILE="$(recipe_field profile)"
LIBRARY_TARGET="$(recipe_field target)"
LIBRARY_FILE="lib${LIBRARY_TARGET//-/_}.a"

echo "==> Building $MERMAN_ARTIFACT_PROFILE static libraries for iOS"
for entry in "${TARGETS[@]}"; do
    read -r rust_target kmp_dir <<< "$entry"
    echo "    -> $rust_target"
    # Run inside the submodule so rustup honors its pinned rust-toolchain.toml.
    (cd "$MERMAN_ROOT" && rustup target add "$rust_target")
    python3 "$MERMAN_ROOT/scripts/artifact_profile_recipe.py" \
        "$MERMAN_ARTIFACT_PROFILE" \
        --build \
        --locked \
        --target-triple "$rust_target"

    source_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/$LIBRARY_FILE"
    destination="$OUT_DIR/$kmp_dir"
    if [[ ! -f "$source_file" ]]; then
        echo "Error: expected iOS artifact not found: $source_file" >&2
        exit 1
    fi
    mkdir -p "$destination"
    cp "$source_file" "$destination/$LIBRARY_FILE"
done

echo "==> iOS libraries copied to $OUT_DIR"
