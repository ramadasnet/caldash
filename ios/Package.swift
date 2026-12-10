// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "CaldashCore",
    platforms: [.macOS(.v12)],
    targets: [
        .target(name: "Caldash", path: "Caldash/Core"),
        .testTarget(name: "CaldashTests", dependencies: ["Caldash"], path: "Tests")
    ]
)
