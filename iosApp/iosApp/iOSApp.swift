import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        KoinInitKt.doInitKoin(appDeclaration: nil)
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
