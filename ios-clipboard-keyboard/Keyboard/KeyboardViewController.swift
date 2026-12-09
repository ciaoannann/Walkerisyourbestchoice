import UIKit
import SwiftUI

/// 鍵盤擴充的進入點。
/// iOS 不允許鍵盤在背景監聽剪貼簿，所以只在「鍵盤顯示時」每秒檢查一次
/// UIPasteboard.changeCount，有變化就記錄下來。
/// 需要使用者在「設定 > 一般 > 鍵盤 > 剪貼簿鍵盤」開啟「允許完整取用」。
final class KeyboardViewController: UIInputViewController {

    private let store = ClipStore.shared
    private let actions = KeyboardActions()
    private var pollTimer: Timer?
    private var lastChangeCount: Int = -1
    private var heightConstraint: NSLayoutConstraint?

    override func viewDidLoad() {
        super.viewDidLoad()

        actions.insert = { [weak self] text in self?.textDocumentProxy.insertText(text) }
        actions.deleteBackward = { [weak self] in self?.textDocumentProxy.deleteBackward() }
        actions.nextKeyboard = { [weak self] in self?.advanceToNextInputMode() }

        let root = ClipboardKeyboardView(store: store, actions: actions)
        let host = UIHostingController(rootView: root)
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false

        addChild(host)
        view.addSubview(host.view)
        NSLayoutConstraint.activate([
            host.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            host.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            host.view.topAnchor.constraint(equalTo: view.topAnchor),
            host.view.bottomAnchor.constraint(equalTo: view.bottomAnchor),
        ])
        host.didMove(toParent: self)

        let h = view.heightAnchor.constraint(equalToConstant: 300)
        h.priority = .defaultHigh
        h.isActive = true
        heightConstraint = h
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        actions.hasFullAccess = hasFullAccess
        actions.showsGlobeKey = needsInputModeSwitchKey
        store.reload()
        checkPasteboard()
        startPolling()
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        pollTimer?.invalidate()
        pollTimer = nil
    }

    private func startPolling() {
        pollTimer?.invalidate()
        pollTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            self?.checkPasteboard()
        }
    }

    /// 剪貼簿有新內容時寫入「最近」
    private func checkPasteboard() {
        guard hasFullAccess else { return }
        let pb = UIPasteboard.general
        guard pb.changeCount != lastChangeCount else { return }
        lastChangeCount = pb.changeCount
        guard pb.hasStrings, let text = pb.string else { return }
        store.capture(text)
    }
}

/// 把 UIInputViewController 的動作傳給 SwiftUI 介面
final class KeyboardActions: ObservableObject {
    @Published var hasFullAccess = false
    @Published var showsGlobeKey = true
    var insert: (String) -> Void = { _ in }
    var deleteBackward: () -> Void = {}
    var nextKeyboard: () -> Void = {}
}
