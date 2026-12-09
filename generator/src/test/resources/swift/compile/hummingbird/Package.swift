// swift-tools-version:6.2
import PackageDescription

let package = Package(
  name: "SundayGenTest",
  platforms: [.macOS(.v15)],
  dependencies: [
    .package(url: "https://github.com/outfoxx/sunday-swift.git", revision: "c4d284208f187fd35ce006bed7d00bcfd3fccf5d", traits: ["HummingbirdServer"]),
    .package(url: "https://github.com/hummingbird-project/hummingbird.git", from: "2.29.0"),
    .package(url: "https://github.com/outfoxx/PotentCodables.git", .upToNextMinor(from: "3.5.3")),
  ],
  targets: [
    .target(name: "SundayGenTest", dependencies: [
      .product(name: "SundayCore", package: "sunday-swift"),
      .product(name: "SundayHummingbird", package: "sunday-swift"),
      .product(name: "Hummingbird", package: "hummingbird"),
      .product(name: "PotentCodables", package: "PotentCodables"),
    ], path: "src"),
    .testTarget(name: "SundayGenTestTests", dependencies: [
      "SundayGenTest", .product(name: "HummingbirdTesting", package: "hummingbird"),
    ], path: "tests"),
  ]
)
