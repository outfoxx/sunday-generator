// swift-tools-version:6.2
import PackageDescription

let package = Package(
  name: "SharedModelsFixture",
  platforms: [.macOS(.v15)],
  dependencies: [
    .package(path: "../sunday-swift", traits: [.defaults, "HummingbirdServer"]),
    .package(url: "https://github.com/apple/swift-nio.git", from: "2.101.0"),
    .package(url: "https://github.com/apple/swift-nio-ssl.git", from: "2.37.2"),
    .package(url: "https://github.com/hummingbird-project/hummingbird.git", from: "2.29.0"),
    .package(url: "https://github.com/outfoxx/PotentCodables.git", .upToNextMinor(from: "3.5.3")),
  ],
  targets: [
    .target(
      name: "OrdersModels",
      dependencies: [
        .product(name: "SundayCore", package: "sunday-swift"),
        .product(name: "PotentCodables", package: "PotentCodables"),
      ],
      path: "Models/OrdersModels"
    ),
    .target(
      name: "OrdersServer",
      dependencies: [
        "OrdersModels",
        .product(name: "SundayHummingbird", package: "sunday-swift"),
        .product(name: "Hummingbird", package: "hummingbird"),
        .product(name: "SundayCore", package: "sunday-swift"),
      ],
      path: "Server/OrdersServer"
    ),
    .target(
      name: "OrdersFixture",
      dependencies: [
        "OrdersModels", "OrdersServer", .product(name: "SundayHummingbird", package: "sunday-swift"),
        .product(name: "Hummingbird", package: "hummingbird"),
      ],
      path: "FixtureSupport",
      resources: [.copy("Downloads")]
    ),
    .executableTarget(
      name: "OrdersListener",
      dependencies: [
        "OrdersFixture", "OrdersServer", .product(name: "Hummingbird", package: "hummingbird"),
        .product(name: "HummingbirdTLS", package: "hummingbird"), .product(name: "NIOSSL", package: "swift-nio-ssl"),
        .product(name: "NIOCore", package: "swift-nio"), .product(name: "SundayHummingbird", package: "sunday-swift"),
      ],
      path: "Listener"
    ),
    .testTarget(
      name: "ModelTests",
      dependencies: ["OrdersModels", .product(name: "SundayCore", package: "sunday-swift")],
      path: "Tests"
    ),
  ]
)

#if os(macOS)
  package.targets += [
    .target(
      name: "OrdersClient",
      dependencies: ["OrdersModels", .product(name: "Sunday", package: "sunday-swift")],
      path: "Client/OrdersClient"
    ),
  ]
#endif

var routeTestDependencies: [Target.Dependency] = [
  .product(name: "SundayHummingbird", package: "sunday-swift"),
  "OrdersModels", "OrdersServer", "OrdersFixture",
  .product(name: "Hummingbird", package: "hummingbird"),
  .product(name: "HummingbirdTesting", package: "hummingbird"),
]
#if os(macOS)
  routeTestDependencies += ["OrdersClient", .product(name: "Sunday", package: "sunday-swift")]
#endif
package.targets.append(.testTarget(name: "RouteTests", dependencies: routeTestDependencies, path: "ClientTests"))

for module in ["RamlServer", "ComposedServer", "MixedParametersServer", "CraftProjectServer"] {
  package.targets.append(.target(
    name: module,
    dependencies: [
      .product(name: "SundayHummingbird", package: "sunday-swift"),
      .product(name: "SundayCore", package: "sunday-swift"),
      .product(name: "Hummingbird", package: "hummingbird"),
      .product(name: "PotentCodables", package: "PotentCodables"),
    ],
    path: module
  ))
}
