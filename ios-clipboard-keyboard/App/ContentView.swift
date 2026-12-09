import SwiftUI
import UniformTypeIdentifiers

/// 主 App：設定教學、管理置頂文字（常用回覆、地址、帳號等）、調整保留時間
struct ContentView: View {
    @ObservedObject var store: ClipStore
    @State private var newSnippet = ""
    @State private var editing: ClipItem?
    @State private var editText = ""

    private let lifetimes: [(String, TimeInterval)] = [
        ("1 小時（同 Gboard）", 3600),
        ("1 天", 86_400),
        ("7 天", 604_800),
        ("永久保留", 0),
    ]

    var body: some View {
        NavigationStack {
            List {
                Section("安裝步驟") {
                    Label("設定 > 一般 > 鍵盤 > 鍵盤 > 新增鍵盤 > 剪貼簿鍵盤", systemImage: "1.circle")
                    Label("點「剪貼簿鍵盤」→ 開啟「允許完整取用」", systemImage: "2.circle")
                    Label("打字時長按 🌐 切換到剪貼簿鍵盤，點卡片即貼上", systemImage: "3.circle")
                    Button("打開設定") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                }

                Section {
                    Toggle("記錄複製的內容", isOn: $store.isRecording)
                    Picker("「最近」保留時間", selection: $store.recentLifetime) {
                        ForEach(lifetimes, id: \.1) { Text($0.0).tag($0.1) }
                    }
                } header: {
                    Text("設定")
                } footer: {
                    Text("置頂的項目不會過期。最近最多保留 \(store.maxRecent) 筆。")
                }

                Section("新增置頂文字") {
                    TextField("例如：1. 定位服務關閉，2. 手機重開機…", text: $newSnippet, axis: .vertical)
                        .lineLimit(2...6)
                    HStack {
                        Button("加入置頂") {
                            store.add(newSnippet, pinned: true)
                            newSnippet = ""
                        }
                        .disabled(newSnippet.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                        Spacer()
                        // PasteButton 由使用者主動點擊，不會跳出「允許貼上」的詢問
                        PasteButton(payloadType: String.self) { strings in
                            if let s = strings.first {
                                DispatchQueue.main.async { store.add(s, pinned: true) }
                            }
                        }
                        .labelStyle(.titleAndIcon)
                    }
                }

                itemSection("已置頂", store.pinned)
                itemSection("最近", store.recent)

                if !store.recent.isEmpty {
                    Button("清除所有「最近」", role: .destructive) { store.clearRecent() }
                }
            }
            .navigationTitle("剪貼簿鍵盤")
            .sheet(item: $editing) { item in
                NavigationStack {
                    TextEditor(text: $editText)
                        .padding()
                        .navigationTitle("編輯")
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("取消") { editing = nil }
                            }
                            ToolbarItem(placement: .confirmationAction) {
                                Button("儲存") { store.update(item, text: editText); editing = nil }
                            }
                        }
                }
            }
        }
    }

    @ViewBuilder
    private func itemSection(_ title: String, _ items: [ClipItem]) -> some View {
        if !items.isEmpty {
            Section(title) {
                ForEach(items) { item in
                    Text(item.text)
                        .lineLimit(3)
                        .swipeActions(edge: .trailing) {
                            Button("刪除", role: .destructive) { store.delete(item) }
                        }
                        .swipeActions(edge: .leading) {
                            Button(item.isPinned ? "取消置頂" : "置頂") { store.togglePin(item) }
                                .tint(.orange)
                            Button("編輯") { editText = item.text; editing = item }
                                .tint(.blue)
                        }
                }
            }
        }
    }
}
