import SwiftUI

@main
struct ClipKeyApp: App {
    @StateObject private var store = ClipStore.shared
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .onChange(of: scenePhase) { phase in
                    // 鍵盤可能在背景改過資料，回到前景時重新讀取
                    if phase == .active { store.reload() }
                }
        }
    }
}
