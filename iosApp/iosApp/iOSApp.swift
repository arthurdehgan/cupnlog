import SwiftUI

// Open iosApp/iosApp.xcodeproj in Xcode, pick your Apple Development Team
// under Signing & Capabilities, and run on an iPhone simulator or device.
// The target's Run Script phase invokes
//   ./gradlew :shared:embedAndSignAppleFrameworkForXcode
// to compile and embed the static `shared` Compose Multiplatform framework.
@main
struct CupNLogApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
