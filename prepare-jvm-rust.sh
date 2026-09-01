#!/usr/bin/env bash
# Build Merman's canonical C ABI dynamic libraries for Compose Desktop/JVM.
#
# Usage:
#   ./prepare-jvm-rust.sh                 # current host
#   ./prepare-jvm-rust.sh --all           # every target supported by this host
#   ./prepare-jvm-rust.sh darwin-aarch64
#   ./prepare-jvm-rust.sh linux-x86-64
#
# Output:
#   library/native/{darwin-aarch64,darwin-x86-64,linux-aarch64,
#                   linux-x86-64,windows-x86-64}/libmerman_ffi.*

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
MERMAN_ROOT="$PROJECT_ROOT/external/merman"
NATIVE_DIR="$PROJECT_ROOT/library/native"
EXPECTED_ARTIFACT_PROFILE="compose-desktop-native"
MERMAN_ARTIFACT_PROFILE="${MERMAN_ARTIFACT_PROFILE:-$EXPECTED_ARTIFACT_PROFILE}"
export MERMAN_ARTIFACT_PROFILE

if [[ "$MERMAN_ARTIFACT_PROFILE" != "$EXPECTED_ARTIFACT_PROFILE" ]]; then
    echo "Error: JVM must use MERMAN_ARTIFACT_PROFILE=$EXPECTED_ARTIFACT_PROFILE" >&2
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
assert_recipe_field triples "aarch64-apple-darwin,aarch64-unknown-linux-gnu,x86_64-apple-darwin,x86_64-pc-windows-gnu,x86_64-unknown-linux-gnu"

if [[ "${MERMAN_CHECK_RECIPE_ONLY:-false}" == "true" ]]; then
    echo "Validated Merman artifact profile: $MERMAN_ARTIFACT_PROFILE"
    exit 0
fi

for tool in cargo rustc rustup; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: required tool not found: $tool" >&2
        exit 1
    fi
done

CARGO_PROFILE="$(recipe_field profile)"
LIBRARY_TARGET="$(recipe_field target)"
LIBRARY_STEM="${LIBRARY_TARGET//-/_}"

TARGETS=(
    "aarch64-apple-darwin         darwin-aarch64     lib${LIBRARY_STEM}.dylib darwin"
    "x86_64-apple-darwin          darwin-x86-64      lib${LIBRARY_STEM}.dylib darwin"
    "aarch64-unknown-linux-gnu    linux-aarch64      lib${LIBRARY_STEM}.so    darwin,linux"
    "x86_64-unknown-linux-gnu     linux-x86-64       lib${LIBRARY_STEM}.so    darwin,linux"
    "x86_64-pc-windows-gnu        windows-x86-64     ${LIBRARY_STEM}.dll      darwin,linux,windows"
)

detect_host_target() {
    rustc -vV | awk '/^host:/ { print $2 }'
}

detect_host_os() {
    case "$1" in
        *apple-darwin) echo "darwin" ;;
        *unknown-linux-gnu) echo "linux" ;;
        *pc-windows-*) echo "windows" ;;
        *) echo "Error: unsupported Rust host target: $1" >&2; exit 1 ;;
    esac
}

target_supported_on_host() {
    local supported_hosts="$1" host_os="$2"
    case ",$supported_hosts," in
        *",$host_os,"*) return 0 ;;
        *) return 1 ;;
    esac
}

find_target_entry() {
    local requested="$1" entry rust_target native_dir
    for entry in "${TARGETS[@]}"; do
        read -r rust_target native_dir _ _ <<< "$entry"
        if [[ "$requested" == "$native_dir" || "$requested" == "$rust_target" ]]; then
            echo "$entry"
            return 0
        fi
    done

    echo "Error: unsupported JVM target '$requested'" >&2
    echo "Supported targets:" >&2
    for entry in "${TARGETS[@]}"; do
        read -r _ native_dir _ _ <<< "$entry"
        echo "  - $native_dir" >&2
    done
    exit 1
}

build_tool_for() {
    local rust_target="$1" host_target="$2" host_os="$3"
    if [[ "$rust_target" == "$host_target" ]]; then
        echo "cargo"
        return
    fi

    case "$rust_target" in
        *apple-darwin)
            if [[ "$host_os" != "darwin" ]]; then
                echo "Error: $host_os cannot build Apple target $rust_target" >&2
                exit 1
            fi
            echo "cargo"
            ;;
        *unknown-linux-gnu|*pc-windows-gnu)
            echo "cargo-zigbuild"
            ;;
        *)
            echo "Error: no cross-compilation route for $rust_target" >&2
            exit 1
            ;;
    esac
}

require_build_tool() {
    if [[ "$1" != "cargo-zigbuild" ]]; then
        return
    fi
    command -v cargo-zigbuild >/dev/null 2>&1 || {
        echo "Error: cargo-zigbuild not found. Install with: cargo install cargo-zigbuild" >&2
        exit 1
    }
    command -v zig >/dev/null 2>&1 || {
        echo "Error: zig not found. Install it before cross-compiling desktop artifacts" >&2
        exit 1
    }
}

build_target() {
    local rust_target="$1" native_dir="$2" lib_file="$3"
    local host_target="$4" host_os="$5" build_tool source_file destination static_file
    build_tool="$(build_tool_for "$rust_target" "$host_target" "$host_os")"
    require_build_tool "$build_tool"

    echo "==> Building $MERMAN_ARTIFACT_PROFILE for $rust_target"
    # Run inside the submodule so rustup honors its pinned rust-toolchain.toml.
    (cd "$MERMAN_ROOT" && rustup target add "$rust_target")
    python3 "$MERMAN_ROOT/scripts/artifact_profile_recipe.py" \
        "$MERMAN_ARTIFACT_PROFILE" \
        --build \
        --locked \
        --build-tool "$build_tool" \
        --target-triple "$rust_target"

    source_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/$lib_file"
    destination="$NATIVE_DIR/$native_dir"
    if [[ ! -f "$source_file" ]]; then
        echo "Error: expected JVM artifact not found: $source_file" >&2
        exit 1
    fi
    mkdir -p "$destination"
    cp "$source_file" "$destination/$lib_file"

    if [[ "$lib_file" == "lib${LIBRARY_STEM}.dylib" ]]; then
        static_file="$MERMAN_ROOT/target/$rust_target/$CARGO_PROFILE/lib${LIBRARY_STEM}.a"
        if [[ ! -f "$static_file" ]]; then
            echo "Error: expected macOS static artifact not found: $static_file" >&2
            exit 1
        fi
        cp "$static_file" "$destination/lib${LIBRARY_STEM}.a"
    fi
    echo "    $rust_target -> $destination/$lib_file"
}

build_one() {
    local requested="$1" host_target host_os rust_target native_dir lib_file supported_hosts
    host_target="$(detect_host_target)"
    host_os="$(detect_host_os "$host_target")"
    read -r rust_target native_dir lib_file supported_hosts <<< "$(find_target_entry "$requested")"
    if ! target_supported_on_host "$supported_hosts" "$host_os"; then
        echo "Error: $native_dir is not supported on host $host_target" >&2
        exit 1
    fi
    build_target "$rust_target" "$native_dir" "$lib_file" "$host_target" "$host_os"
}

build_host() {
    local host_target
    host_target="$(detect_host_target)"
    case "$host_target" in
        aarch64-apple-darwin|x86_64-apple-darwin|aarch64-unknown-linux-gnu|x86_64-unknown-linux-gnu|x86_64-pc-windows-gnu)
            build_one "$host_target"
            ;;
        x86_64-pc-windows-msvc)
            build_one "windows-x86-64"
            ;;
        *)
            echo "Error: host target $host_target has no desktop artifact mapping" >&2
            exit 1
            ;;
    esac
}

build_all() {
    local host_target host_os entry rust_target native_dir lib_file supported_hosts selected=0
    host_target="$(detect_host_target)"
    host_os="$(detect_host_os "$host_target")"
    for entry in "${TARGETS[@]}"; do
        read -r rust_target native_dir lib_file supported_hosts <<< "$entry"
        if target_supported_on_host "$supported_hosts" "$host_os"; then
            selected=1
            build_target "$rust_target" "$native_dir" "$lib_file" "$host_target" "$host_os"
        fi
    done
    if [[ "$selected" -eq 0 ]]; then
        echo "Error: no desktop targets are supported on host $host_target" >&2
        exit 1
    fi
    echo "==> JVM libraries copied to $NATIVE_DIR"
}

case "${1:-}" in
    --all) build_all ;;
    "") build_host ;;
    *) build_one "$1" ;;
esac
