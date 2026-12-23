#!/usr/bin/env bash
# Runs Maven with a Java and a Maven that Tycho accepts, downloaded into .tools/ if the machine has none.
#   scripts/build.sh          mvn verify: the update site in site/target, and the tests in a real Eclipse (needs a display)
#   scripts/build.sh <...>    mvn <...>
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/tools.sh
[ $# -gt 0 ] || set -- verify
exec "$MVN" "$@"
