import SwiftUI

// Xcode project setup (once, on a Mac with Xcode — this repo was scaffolded
// on a machine without it, so iosApp.xcodeproj is created by hand there):
// 1. Create a new iOS App project (SwiftUI) named "iosApp" in iosApp/.
// 2. Replace its generated sources with iOSApp.swift / ContentView.swift.
// 3. Add a Run Script build phase (before Compile Sources) that runs
//    "$SRCROOT/../gradlew :shared:embedAndSignAppleFrameworkForXcode"
//    (the standard JetBrains Compose Multiplatform integration script;
//    see https://kotlinlang.org/docs/multiplatform/multiplatform-project-recommended-structure.html).
// 4. The script builds the static "shared" framework from :shared
//    (iosArm64 / iosSimulatorArm64) and links it into the app target.
@main
struct CupNLogApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
