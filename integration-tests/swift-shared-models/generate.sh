#!/usr/bin/env bash
set -euo pipefail

# Prepare an external SwiftPM consumer next to a checkout of sunday-swift.
fixture=$(cd "$(dirname "$0")" && pwd)
cli=${SUNDAY_CLI:-"$fixture/../../cli/build/install/sunday-generator/bin/sunday-generator"}
dest=${1:?Usage: generate.sh /path/to/consumer}
mkdir -p "$dest/Models" "$dest/Client" "$dest/Server" "$dest/MainServer" "$dest/RawServer"
cp "$fixture/Package.swift" "$fixture/Package.resolved" "$dest"
mkdir -p "$dest/Tests" "$dest/ClientTests"
mkdir -p "$dest/FixtureSupport" "$dest/Listener"
cp "$fixture/ClientTests/"*.swift "$dest/ClientTests"
cp "$fixture/FixtureSupport/"*.swift "$dest/FixtureSupport"
cp -R "$fixture/FixtureSupport/Downloads" "$dest/FixtureSupport/"
cp "$fixture/Listener/"*.swift "$dest/Listener"
cp "$fixture/Tests/ModelTests.swift" "$dest/Tests"
contracts=("$fixture/order-events.raml" "$fixture/orders.yaml")
options=(swift/sunday -use-sunday-core -no-add-generated-header)
"$cli" "${options[@]}" -category models -category problems -out "$dest/Models" "${contracts[@]}"
"$cli" "${options[@]}" -category services -out "$dest/Client" "${contracts[@]}"
"$cli" swift/hummingbird -profile deadline-test -sse-response-mode outbound-event -no-add-generated-header -category services -out "$dest/MainServer" "${contracts[@]}"
mkdir -p "$dest/Server/OrdersServer"
cp "$dest/MainServer/OrdersServer/"*.swift "$dest/Server/OrdersServer/"

"$cli" swift/hummingbird -sse-response-mode raw -service-suffix RawAPI -no-add-generated-header \
  -category services -out "$dest/RawServer" "$fixture/order-events.raml"
# Each invocation owns its output directory. Compile both route variants in OrdersServer.
cp "$dest/RawServer/OrdersServer/"*.swift "$dest/Server/OrdersServer/"

for target in Client Server; do
  mkdir -p "$dest/Secured$target"
  if [[ "$target" == Client ]]; then
    output=(swift/sunday)
  else
    output=(swift/hummingbird -services-from-tags -aggregate-services -aggregate-service-name SecuredRoutes)
  fi
  "$cli" "${output[@]}" -service-suffix SecuredAPI -no-add-generated-header -category services \
    -out "$dest/Secured$target" "$fixture/secured-orders.yaml"
  cp "$dest/Secured$target/Orders$target/"*.swift "$dest/$target/Orders$target/"
done

for target in Client Server; do
  mkdir -p "$dest/Access$target"
  if [[ "$target" == Client ]]; then framework=swift/sunday; else framework=swift/hummingbird; fi
  "$cli" "$framework" -service-suffix AccessAPI -category services -no-add-generated-header \
    -out "$dest/Access$target" "$fixture/access.yaml"
  cp "$dest/Access$target/Orders$target/"*.swift "$dest/$target/Orders$target/"
done
mkdir -p "$dest/PeerServer"
"$cli" swift/hummingbird -service-suffix PeerAPI -category services -no-add-generated-header \
  -out "$dest/PeerServer" "$fixture/peer.yaml"
cp "$dest/PeerServer/OrdersServer/"*.swift "$dest/Server/OrdersServer/"

# Compile each supported frontend independently and a composed, split-service contract.
resources="$fixture/../../generator/src/test/resources"
raml="$resources/raml/ir/composition-identity.raml"
asyncapi="$fixture/frontends/counts.asyncapi.yaml"
openapi="$fixture/frontends/stock.openapi.yaml"
for target in RamlServer ComposedServer MixedParametersServer CraftProjectServer; do
  case "$target" in
    RamlServer) inputs=("$raml");;
    ComposedServer) inputs=("$raml" "$openapi" "$asyncapi");;
    MixedParametersServer) inputs=("$resources/raml/resource-gen/req-mixed-params-inline-types.raml");;
    CraftProjectServer) inputs=("$resources/raml/ir/craft-project.raml");;
  esac
  mkdir -p "$dest/$target"
  "$cli" swift/hummingbird -aggregate-services -aggregate-service-name CraftRoutes \
    -no-add-generated-header -out "$dest/$target" "${inputs[@]}"
done

# Generate each live SSE surface independently. Only the project stream combines two source documents.
for stream in Counts Revisions Projects; do
  case "$stream" in
    Counts) inputs=("$asyncapi");;
    Revisions) inputs=("$fixture/frontends/revisions.asyncapi.yaml");;
    Projects) inputs=("$fixture/../../generator/src/test/resources/openapi/ir/event-stream-framing-3.1.yaml"
                      "$fixture/../../generator/src/test/resources/asyncapi/ir/http-and-broker-events.yaml");;
  esac
  streamOut="$dest/Streams/$stream"
  mkdir -p "$streamOut/client" "$streamOut/server"
  args=(-service-suffix StreamAPI --placement-config "$fixture/frontends/placement.yaml" -no-add-generated-header)
  "$cli" swift/sunday -use-sunday-core -no-client-config "${args[@]}" -out "$streamOut/client" "${inputs[@]}"
  "$cli" swift/hummingbird "${args[@]}" -category services -out "$streamOut/server" "${inputs[@]}"
  cp -R "$streamOut/client/OrdersModels/." "$dest/Models/OrdersModels/"
  cp "$streamOut/client/OrdersClient/"*.swift "$dest/Client/OrdersClient/"
  cp "$streamOut/server/OrdersServer/"*.swift "$dest/Server/OrdersServer/"
done
