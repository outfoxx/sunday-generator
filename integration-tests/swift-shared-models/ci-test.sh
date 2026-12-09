#!/usr/bin/env bash
set -euo pipefail

fixture=$(cd "$(dirname "$0")" && pwd)
cd "$fixture/../../../consumer"
swift test --force-resolved-versions
gradle="$fixture/build/generated/sources/sunday"
for variant in MainServer:ordersServer RawServer:rawOrdersServer; do
  cli="$PWD/${variant%:*}/OrdersServer"
  plugin="$gradle/sundayGenerate_${variant#*:}/OrdersServer"
  # Replace exactly the CLI-owned files so compilation detects missing Gradle output.
  for file in "$cli/"*.swift; do rm "Server/OrdersServer/${file##*/}"; done
  cp "$plugin/"*.swift Server/OrdersServer/
done
swift build --force-resolved-versions
for variant in MainServer:ordersServer RawServer:rawOrdersServer; do
  diff -ru "$PWD/${variant%:*}/OrdersServer" "$gradle/sundayGenerate_${variant#*:}/OrdersServer"
done

# Start a separate resolution so a prior server build cannot hide a client-only dependency.
mkdir ../client-only
cp "$fixture/client-only/Package.swift" "$fixture/client-only/Package.resolved" ../client-only/
cp -R Models/OrdersModels ../client-only/Models
if [[ $(uname -s) == Darwin ]]; then cp -R Client/OrdersClient ../client-only/Client; fi
cd ../client-only
swift build --force-resolved-versions
if [[ -d .build/checkouts/hummingbird ]] || grep -Eq '"identity"[[:space:]]*:[[:space:]]*"hummingbird"' Package.resolved; then
  echo "The default-trait consumer resolved Hummingbird" >&2
  exit 1
fi
echo "Default-trait Orders consumer built without resolving Hummingbird"
