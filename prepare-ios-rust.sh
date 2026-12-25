#!/usr/bin/env bash
# Build Merman's rendering-focused C ABI static libraries for Kotlin/Native cinterop.
#
# Output:
#   native/ios/ios_arm64/libmerman_ffi.a
#   native/ios/ios_simulator_arm64/libmerman_ffi.a

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
MERMAN_ROOT="$PROJECT_ROOT/external/merman"
OUT_DIR="$PROJECT_ROOT/native/ios"
CARGO_PROFILE="native-distribution"
CARGO_FEATURES="all-diagrams,draw-list,layout-cytoscape,layout-dagre,layout-elk,layout-shoal,math,parity-svg,rough-svg,svg"
LIBRARY_FILE="libmerman_ffi.a"

if [[ ! -f "$MERMAN_ROOT/Cargo.toml" ]]; then
    echo "Error: Merman submodule is not initialized at $MERMAN_ROOT" >&2
    echo "Run: git submodule update --init --recursive" >&2
    exit 1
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

echo "==> Building merman-ffi ($CARGO_FEATURES) static libraries for iOS"
for entry in "${TARGETS[@]}"; do
    read -r rust_target kmp_dir <<< "$entry"
    echo "    -> $rust_target"
    (
        cd "$MERMAN_ROOT"
        rustup target add "$rust_target"
        cargo build \
            --profile "$CARGO_PROFILE" \
            --package merman-ffi \
            --lib \
            --manifest-path "$MERMAN_ROOT/crates/merman-ffi/Cargo.toml" \
            --locked \
            --no-default-features \
            --features "$CARGO_FEATURES" \
            --target "$rust_target"
    )

    source_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/$LIBRARY_FILE"
    destination="$OUT_DIR/$kmp_dir"
    if [[ ! -f "$source_file" ]]; then
        echo "Error: expected iOS artifact not found: $source_file" >&2
        exit 1
    fi
    mkdir -p "$destination"
    cp "$source_file" "$destination/$LIBRARY_FILE"
    echo "    $rust_target -> $destination/$LIBRARY_FILE"
done

echo "==> iOS libraries copied to $OUT_DIR"
