// swift-tools-version:6.2
import PackageDescription

let package = Package(
  name: "OrdersClientOnly",
  platforms: [.macOS(.v15)],
  dependencies: [
    .package(path: "../sunday-swift"),
    .package(url: "https://github.com/outfoxx/PotentCodables.git", .upToNextMinor(from: "3.5.3")),
  ],
  targets: [
    .target(name: "OrdersModels", dependencies: [
      .product(name: "SundayCore", package: "sunday-swift"),
      .product(name: "PotentCodables", package: "PotentCodables"),
    ], path: "Models"),
  ]
)

#if os(macOS)
  package.targets.append(.target(name: "OrdersClient", dependencies: [
    "OrdersModels", .product(name: "Sunday", package: "sunday-swift"),
  ], path: "Client"))
#endif
