#!/usr/bin/env bash
# CI of the FML plug-in for Eclipse (ECLIPSE-F-3), run by the Jenkins job openflexo-eclipse-3.0 at the root of the repository, on a Linux
# agent with a display (Xvnc). Locally: scripts/ci.sh (no publication without PUBLISH=true).
#
#   OPENFLEXO_VERSION  OpenFlexo version of the server and of the adapters embedded, default 3.0-SNAPSHOT (Artifactory)
#   OPENFLEXO_WORKSPACE  folder holding the repositories: their local builds are embedded instead of those of Artifactory (to try locally)
#   PUBLISH=true       copies the update site to the download server: its zip in the folder of the day, and update-site/, at a fixed
#                      address that Eclipse looks at to find updates
#   FORCE=true         accepts that the folder of the day already exists on the download server (it is replaced)
#   DRY_RUN=true       with PUBLISH=true: prepares what would be published (build/publish/) and sends nothing
#   DOWNLOAD_TARGET    user@host of the download server, default jenkins@openflexo.org (the host of downloads.openflexo.org)
#   DOWNLOAD_ROOT      directory on that server, default ~/downloads/FML-Eclipse
#
# The version of the plug-in is 3.0.0.<date and time of the build>, set by Tycho: each build is an update of the previous ones.
set -euo pipefail
cd "$(dirname "$0")/.."

OPENFLEXO_VERSION="${OPENFLEXO_VERSION:-3.0-SNAPSHOT}"
DOWNLOAD_TARGET="${DOWNLOAD_TARGET:-jenkins@openflexo.org}"
DOWNLOAD_ROOT="${DOWNLOAD_ROOT:-~/downloads/FML-Eclipse}"

step() { echo; echo "=== $*"; }

step "Tools"
. scripts/tools.sh
"$MVN" --version

if [ -n "${OPENFLEXO_WORKSPACE:-}" ]; then
  step "Server and adapters from $OPENFLEXO_WORKSPACE"
  "$JAVA_HOME/bin/java" scripts/Prepare.java --from-local "$OPENFLEXO_WORKSPACE"
else
  step "Server and adapters from Artifactory ($OPENFLEXO_VERSION)"
  "$JAVA_HOME/bin/java" scripts/Prepare.java --version "$OPENFLEXO_VERSION"
fi

step "Build and tests"
# An Eclipse that hangs under Xvnc must not block the job (its builds do not run concurrently): 30 minutes at most
limit=()
if command -v timeout > /dev/null; then limit=(timeout --kill-after=30 1800); fi
${limit[@]+"${limit[@]}"} "$MVN" --batch-mode --no-transfer-progress clean verify

# 3.0.0.<date and time>, read from the name of the main feature
feature="$(basename site/target/repository/features/org.openflexo.eclipse.fml.feature_*.jar .jar)"
version="${feature##*_}"
step "Built $version"

if [ "${PUBLISH:-false}" = "true" ]; then
  step "Publication to $DOWNLOAD_TARGET:$DOWNLOAD_ROOT"
  date_dir="$(date +%Y-%m-%d)"
  rm -rf build/publish
  mkdir -p "build/publish/$date_dir"
  cp site/target/org.openflexo.eclipse.site-*.zip "build/publish/$date_dir/fml-eclipse-$version.zip"
  ( cd "build/publish/$date_dir" && { sha256sum -- *.zip 2>/dev/null || shasum -a 256 -- *.zip ; } > SHA256SUMS )
  cp -R site/target/repository build/publish/update-site.new
  dest="$DOWNLOAD_ROOT/$OPENFLEXO_VERSION"
  if [ "${DRY_RUN:-false}" = "true" ]; then
    echo "Dry run: nothing sent. Would copy to $DOWNLOAD_TARGET:$dest:"
    find build/publish -type f
    exit 0
  fi
  ssh_opts="-o BatchMode=yes -o StrictHostKeyChecking=accept-new"
  if ssh $ssh_opts "$DOWNLOAD_TARGET" "test -e $dest/$date_dir"; then
    [ "${FORCE:-false}" = "true" ] || { echo "$dest/$date_dir already exists on the server (FORCE=true to replace it)"; exit 1; }
    ssh $ssh_opts "$DOWNLOAD_TARGET" "rm -rf $dest/$date_dir"
  fi
  ssh $ssh_opts "$DOWNLOAD_TARGET" "mkdir -p $dest && rm -rf $dest/update-site.new"
  scp $ssh_opts -r "build/publish/$date_dir" build/publish/update-site.new "$DOWNLOAD_TARGET:$dest/"
  # The site is swapped once complete: an Eclipse never reads half of it
  ssh $ssh_opts "$DOWNLOAD_TARGET" "rm -rf $dest/update-site && mv $dest/update-site.new $dest/update-site"
  echo "Published in $DOWNLOAD_TARGET:$dest ($date_dir and update-site)"
fi
