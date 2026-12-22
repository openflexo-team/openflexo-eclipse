#!/bin/sh
# Fills the plug-in with the server, its grammar and its editing rules, from a local build of openflexo-core.
#   scripts/prepare.sh [<distribution>]
# The distribution is a folder holding lib/, editor/ and fml-lsp.json; default: openflexo-core/fml-lsp/build/install/fml-lsp of the
# workspace, built from openflexo-dev by ./gradlew :openflexo-core:fml-lsp:installDist
set -e
here=$(cd "$(dirname "$0")/.." && pwd)
plugin="$here/plugins/org.openflexo.eclipse.fml"
dist="${1:-$here/../openflexo-core/fml-lsp/build/install/fml-lsp}"
[ -f "$dist/fml-lsp.json" ] && [ -d "$dist/editor" ] || { echo "No server at $dist (fml-lsp.json, editor/): build it first" >&2; exit 1; }
rm -rf "$plugin/server" "$plugin/syntaxes"
mkdir -p "$plugin/server" "$plugin/syntaxes"
cp -R "$dist/lib" "$dist/fml-lsp.json" "$plugin/server/"
cp "$dist/editor/fml.tmLanguage.json" "$dist/editor/language-configuration.json" "$plugin/syntaxes/"
