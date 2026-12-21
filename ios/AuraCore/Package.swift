// swift-tools-version: 5.9
import PackageDescription

// Everything that needs neither a screen nor the model engine, so `swift test` runs it on a Mac.
let package = Package(
    name: "AuraCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "AuraCore", targets: ["AuraCore"])],
    targets: [
        .target(name: "AuraCore"),
        .testTarget(name: "AuraCoreTests", dependencies: ["AuraCore"]),
    ]
)
