import Foundation
import Combine

/// 一筆剪貼簿紀錄（App 與鍵盤擴充共用）
struct ClipItem: Codable, Identifiable, Equatable {
    var id = UUID()
    var text: String
    var createdAt = Date()
    var isPinned = false
}

/// 剪貼簿資料庫：透過 App Group 的 UserDefaults 讓主 App 與鍵盤共用資料。
/// 行為仿照 Android Gboard：
///  - 「最近」：未置頂的項目，預設保留 1 小時、最多 20 筆
///  - 「已置頂」：永久保留，直到使用者取消置頂或刪除
final class ClipStore: ObservableObject {
    /// ⚠️ 改成你自己在 Apple Developer 後台建立的 App Group ID（App 與鍵盤兩個 target 要一致）
    static let appGroup = "group.com.example.clipkey"
    static let shared = ClipStore()

    private enum Keys {
        static let items = "clip.items"
        static let recording = "clip.recording"
        static let lifetime = "clip.recentLifetime"
    }

    @Published private(set) var items: [ClipItem] = []

    /// 對應 Gboard 剪貼簿右上角的開關：關閉時不再記錄新的複製內容
    @Published var isRecording: Bool {
        didSet { defaults.set(isRecording, forKey: Keys.recording) }
    }

    /// 「最近」項目保留秒數；0 代表永久保留
    @Published var recentLifetime: TimeInterval {
        didSet { defaults.set(recentLifetime, forKey: Keys.lifetime); purgeExpired() }
    }

    let maxRecent = 20
    private let defaults: UserDefaults

    init(defaults: UserDefaults = UserDefaults(suiteName: ClipStore.appGroup) ?? .standard) {
        self.defaults = defaults
        self.isRecording = defaults.object(forKey: Keys.recording) as? Bool ?? true
        self.recentLifetime = defaults.object(forKey: Keys.lifetime) as? TimeInterval ?? 60 * 60
        reload()
    }

    // MARK: - 讀取

    var recent: [ClipItem] {
        items.filter { !$0.isPinned }.sorted { $0.createdAt > $1.createdAt }
    }

    var pinned: [ClipItem] {
        items.filter { $0.isPinned }.sorted { $0.createdAt > $1.createdAt }
    }

    /// 從共用儲存區重新讀取（另一個程序可能已修改）
    func reload() {
        if let data = defaults.data(forKey: Keys.items),
           let decoded = try? JSONDecoder().decode([ClipItem].self, from: data) {
            items = decoded
        } else {
            items = []
        }
        purgeExpired()
    }

    // MARK: - 寫入

    /// 記錄一筆新複製的文字（由鍵盤偵測到剪貼簿變化時呼叫）
    func capture(_ text: String) {
        guard isRecording else { return }
        add(text, pinned: false)
    }

    /// 新增項目；若內容已存在，未置頂者移到最上面
    func add(_ text: String, pinned: Bool) {
        reload()
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }

        if let idx = items.firstIndex(where: { $0.text == text }) {
            if pinned { items[idx].isPinned = true }
            if !items[idx].isPinned { items[idx].createdAt = Date() }
        } else {
            items.append(ClipItem(text: text, isPinned: pinned))
        }
        enforceLimit()
        save()
    }

    func togglePin(_ item: ClipItem) {
        guard let idx = items.firstIndex(where: { $0.id == item.id }) else { return }
        items[idx].isPinned.toggle()
        items[idx].createdAt = Date()
        enforceLimit()
        save()
    }

    func update(_ item: ClipItem, text: String) {
        guard let idx = items.firstIndex(where: { $0.id == item.id }) else { return }
        items[idx].text = text
        save()
    }

    func delete(_ item: ClipItem) {
        items.removeAll { $0.id == item.id }
        save()
    }

    func delete(ids: Set<UUID>) {
        items.removeAll { ids.contains($0.id) }
        save()
    }

    func clearRecent() {
        items.removeAll { !$0.isPinned }
        save()
    }

    // MARK: - 內部

    private func purgeExpired() {
        guard recentLifetime > 0 else { return }
        let cutoff = Date().addingTimeInterval(-recentLifetime)
        let before = items.count
        items.removeAll { !$0.isPinned && $0.createdAt < cutoff }
        if items.count != before { save() }
    }

    private func enforceLimit() {
        let overflow = recent.dropFirst(maxRecent).map(\.id)
        if !overflow.isEmpty { items.removeAll { overflow.contains($0.id) } }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(items) {
            defaults.set(data, forKey: Keys.items)
        }
        objectWillChange.send()
    }
}
