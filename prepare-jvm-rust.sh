#!/usr/bin/env bash
# Build Merman's rendering-focused C ABI dynamic libraries for Compose Desktop/JVM.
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
CARGO_PROFILE="native-distribution"
CARGO_FEATURES="all-diagrams,draw-list,layout-cytoscape,layout-dagre,layout-elk,layout-shoal,math,parity-svg,rough-svg,svg"
LIBRARY_STEM="merman_ffi"

if [[ ! -f "$MERMAN_ROOT/Cargo.toml" ]]; then
    echo "Error: Merman submodule is not initialized at $MERMAN_ROOT" >&2
    echo "Run: git submodule update --init --recursive" >&2
    exit 1
fi

for tool in cargo rustc rustup; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: required tool not found: $tool" >&2
        exit 1
    fi
done

TARGETS=(
    "aarch64-apple-darwin         darwin-aarch64     lib${LIBRARY_STEM}.dylib darwin"
    "x86_64-apple-darwin          darwin-x86-64      lib${LIBRARY_STEM}.dylib darwin"
    "aarch64-unknown-linux-gnu    linux-aarch64      lib${LIBRARY_STEM}.so    darwin,linux"
    "x86_64-unknown-linux-gnu     linux-x86-64       lib${LIBRARY_STEM}.so    darwin,linux"
    "x86_64-pc-windows-gnu        windows-x86-64     ${LIBRARY_STEM}.dll      darwin,linux,windows"
)

detect_host_target() {
    (cd "$MERMAN_ROOT" && rustc -vV) | awk '/^host:/ { print $2 }'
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
        echo "build"
        return
    fi

    case "$rust_target" in
        *apple-darwin)
            if [[ "$host_os" != "darwin" ]]; then
                echo "Error: $host_os cannot build Apple target $rust_target" >&2
                exit 1
            fi
            echo "build"
            ;;
        *unknown-linux-gnu|*pc-windows-gnu)
            echo "zigbuild"
            ;;
        *)
            echo "Error: no cross-compilation route for $rust_target" >&2
            exit 1
            ;;
    esac
}

require_build_tool() {
    if [[ "$1" != "zigbuild" ]]; then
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
    local host_target="$4" host_os="$5" cargo_subcmd source_file destination static_file
    cargo_subcmd="$(build_tool_for "$rust_target" "$host_target" "$host_os")"
    require_build_tool "$cargo_subcmd"

    echo "==> Building merman-ffi ($CARGO_FEATURES) for $rust_target"
    (
        cd "$MERMAN_ROOT"
        rustup target add "$rust_target"
        cargo "$cargo_subcmd" \
            --profile "$CARGO_PROFILE" \
            --package merman-ffi \
            --lib \
            --manifest-path "$MERMAN_ROOT/crates/merman-ffi/Cargo.toml" \
            --locked \
            --no-default-features \
            --features "$CARGO_FEATURES" \
            --target "$rust_target"
    )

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
