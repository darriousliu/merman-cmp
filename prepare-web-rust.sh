#!/usr/bin/env bash
# Build the Scene-only @mermanjs/web-scene browser package from the Rust submodule.
#
# The Merman Web workspace currently assembles its admitted packages as one
# lockstep group, so the canonical build runs the workspace and then projects
# only @mermanjs/web-scene into a stable local-package directory for Gradle/Kotlin JS.
#
# Output:
#   library/npm/@mermanjs/web-scene/package.json
#   library/npm/@mermanjs/web-scene/{artifacts,dist,...}

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
MERMAN_ROOT="$PROJECT_ROOT/external/merman"
WEB_ROOT="$MERMAN_ROOT/platforms/web"
PACKAGE_ROOT="$WEB_ROOT/packages/scene"
OUTPUT_SCOPE="$PROJECT_ROOT/library/npm/@mermanjs"
OUTPUT_PACKAGE="$OUTPUT_SCOPE/web-scene"
EXPECTED_ARTIFACT_PROFILE="web-scene"
MERMAN_ARTIFACT_PROFILE="${MERMAN_ARTIFACT_PROFILE:-$EXPECTED_ARTIFACT_PROFILE}"
export MERMAN_ARTIFACT_PROFILE

if [[ "$MERMAN_ARTIFACT_PROFILE" != "$EXPECTED_ARTIFACT_PROFILE" ]]; then
    echo "Error: Web must use MERMAN_ARTIFACT_PROFILE=$EXPECTED_ARTIFACT_PROFILE" >&2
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

assert_recipe_field package "merman-wasm"
assert_recipe_field profile "wasm-size"
assert_recipe_field default-features "false"
assert_recipe_field target "merman_wasm"
assert_recipe_field target-kinds "cdylib,rlib"
assert_recipe_field crate-types "cdylib,rlib"
assert_recipe_field features "layout-cytoscape,layout-elk,math,scene"
assert_recipe_field triples "wasm32-unknown-unknown"

if [[ "${MERMAN_CHECK_RECIPE_ONLY:-false}" == "true" ]]; then
    echo "Validated Merman artifact profile: $MERMAN_ARTIFACT_PROFILE"
    exit 0
fi

for tool in cargo node npm rustup wasm-pack; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: required tool not found: $tool" >&2
        exit 1
    fi
done

# Run inside the submodule so rustup honors its pinned rust-toolchain.toml.
(cd "$MERMAN_ROOT" && rustup target add wasm32-unknown-unknown)

echo "==> Installing locked @mermanjs/web workspace dependencies"
npm ci --ignore-scripts --prefix "$WEB_ROOT"

echo "==> Building Merman's descriptor-owned browser package group"
npm run build --prefix "$WEB_ROOT"
npm run verify:packages --prefix "$WEB_ROOT"

required_paths=(
    package.json
    artifacts
    dist
    LICENSE
    README.md
    THIRD_PARTY_LICENSES
    THIRD_PARTY_NOTICES.md
)
for relative in "${required_paths[@]}"; do
    if [[ ! -e "$PACKAGE_ROOT/$relative" ]]; then
        echo "Error: built @mermanjs/web-scene package is missing $relative" >&2
        exit 1
    fi
done

mkdir -p "$OUTPUT_SCOPE"
stage="$OUTPUT_SCOPE/.web-stage-$$"
rm -rf -- "$stage"
mkdir -p "$stage"
trap 'rm -rf -- "$stage"' EXIT

for relative in "${required_paths[@]}"; do
    cp -R "$PACKAGE_ROOT/$relative" "$stage/"
done

node -e '
const fs = require("node:fs");
const manifest = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
if (manifest.name !== "@mermanjs/web-scene") {
  throw new Error(`unexpected package name: ${manifest.name}`);
}
' "$stage/package.json"

rm -rf -- "$OUTPUT_PACKAGE"
mv "$stage" "$OUTPUT_PACKAGE"
trap - EXIT

echo "==> Local @mermanjs/web-scene package copied to $OUTPUT_PACKAGE"
