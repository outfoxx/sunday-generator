#!/usr/bin/env bash
set -euo pipefail

fixture=$(cd "$(dirname "$0")" && pwd)
repo=$(cd "$fixture/../.." && pwd)
workspace=$(dirname "$repo")
for project in "$repo" "$workspace/sunday-swift"; do
  if [[ -n $(git -C "$project" status --porcelain) ]]; then
    echo "Orders CI requires a clean checkout: $project" >&2
    exit 1
  fi
  git -C "$project" log -1 --format="$(basename "$project") %H"
done
# A leftover consumer could supply a file that one of the generators stopped emitting.
mkdir "$workspace/consumer"
cd "$repo"
./gradlew -PuseLocalSundayKt=false :cli:installDist
SUNDAY_CLI="$repo/cli/build/install/sunday-generator/bin/sunday-generator" "$fixture/generate.sh" "$workspace/consumer"
./gradlew -PuseLocalSundayKt=false -p "$fixture" sundayGenerate_ordersServer sundayGenerate_rawOrdersServer
