import SwiftUI

/// 仿 Android Gboard 的剪貼簿面板：
///  標題列（剪貼簿 / 開關 / 鉛筆編輯）→「最近」卡片 →「已置頂」卡片 → 底部功能列
struct ClipboardKeyboardView: View {
    @ObservedObject var store: ClipStore
    @ObservedObject var actions: KeyboardActions

    @State private var isEditing = false
    @State private var selection = Set<UUID>()
    @State private var toast: String?

    private let columns = [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)]

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider()
            if !actions.hasFullAccess {
                fullAccessBanner
            } else if !store.isRecording && store.items.isEmpty {
                placeholder("剪貼簿已關閉，開啟右上角開關即可開始記錄複製的內容")
            } else if store.items.isEmpty {
                placeholder("複製文字後會顯示在這裡\n長按或用鉛筆可置頂常用文字")
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 6) {
                        if !store.recent.isEmpty { section("最近", store.recent) }
                        if !store.pinned.isEmpty { section("已置頂", store.pinned) }
                    }
                    .padding(.horizontal, 8)
                    .padding(.bottom, 8)
                }
            }
            bottomBar
        }
        .background(Color(.systemGray6))
        .overlay(alignment: .top) {
            if let toast {
                Text(toast)
                    .font(.footnote)
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(.ultraThinMaterial, in: Capsule())
                    .padding(.top, 48)
                    .transition(.opacity)
            }
        }
    }

    // MARK: - 標題列

    private var header: some View {
        HStack(spacing: 14) {
            if isEditing {
                Button { isEditing = false; selection.removeAll() } label: {
                    Image(systemName: "xmark")
                }
                Text(selection.isEmpty ? "選取項目" : "已選取 \(selection.count) 項")
                    .font(.headline)
                Spacer()
                Button { pinSelection() } label: { Image(systemName: "pin") }
                    .disabled(selection.isEmpty)
                Button(role: .destructive) { store.delete(ids: selection); selection.removeAll() } label: {
                    Image(systemName: "trash")
                }
                .disabled(selection.isEmpty)
            } else {
                Image(systemName: "doc.on.clipboard")
                Text("剪貼簿").font(.headline)
                Spacer()
                Toggle("", isOn: $store.isRecording)
                    .labelsHidden()
                    .scaleEffect(0.8)
                Button { isEditing = true } label: { Image(systemName: "pencil") }
                    .disabled(store.items.isEmpty)
            }
        }
        .font(.system(size: 18))
        .foregroundColor(.primary)
        .padding(.horizontal, 12)
        .frame(height: 44)
    }

    // MARK: - 卡片區

    private func section(_ title: String, _ items: [ClipItem]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.caption.bold())
                .foregroundColor(.secondary)
                .padding(.top, 6)
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(items) { card($0) }
            }
        }
    }

    private func card(_ item: ClipItem) -> some View {
        let selected = selection.contains(item.id)
        return ZStack(alignment: .topTrailing) {
            Text(item.text)
                .font(.system(size: 14))
                .foregroundColor(.primary)
                .lineLimit(5)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, minHeight: 56, alignment: .topLeading)
                .padding(10)
            if isEditing {
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .foregroundColor(selected ? .accentColor : .secondary)
                    .padding(6)
            } else if item.isPinned {
                Image(systemName: "pin.fill")
                    .font(.system(size: 10))
                    .foregroundColor(.secondary)
                    .padding(6)
            }
        }
        .background(
            RoundedRectangle(cornerRadius: 10)
                .fill(Color(.systemBackground))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(selected ? Color.accentColor : .clear, lineWidth: 2)
        )
        .contentShape(Rectangle())
        // 點一下貼上、長按切換置頂（SwiftUI 會自動區分 tap 與 long press）
        // 鍵盤擴充中 contextMenu 不穩定，所以不用長按選單
        .onTapGesture {
            if isEditing {
                if selected { selection.remove(item.id) } else { selection.insert(item.id) }
            } else {
                actions.insert(item.text)
            }
        }
        .onLongPressGesture(minimumDuration: 0.5) {
            guard !isEditing else { return }
            store.togglePin(item)
            flash(item.isPinned ? "已取消置頂" : "已置頂")
        }
    }

    // MARK: - 底部功能列（切換鍵盤 / 空白 / 刪除 / 換行）

    private var bottomBar: some View {
        HStack(spacing: 6) {
            if actions.showsGlobeKey {
                key(systemImage: "globe", width: 44) { actions.nextKeyboard() }
            }
            key(title: "空格") { actions.insert(" ") }
            key(systemImage: "delete.left", width: 56) { actions.deleteBackward() }
            key(systemImage: "return", width: 56) { actions.insert("\n") }
        }
        .padding(.horizontal, 6)
        .padding(.vertical, 6)
    }

    private func key(title: String? = nil, systemImage: String? = nil,
                     width: CGFloat? = nil, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Group {
                if let systemImage { Image(systemName: systemImage) } else { Text(title ?? "") }
            }
            .font(.system(size: 17))
            .foregroundColor(.primary)
            .frame(maxWidth: width ?? .infinity, minHeight: 42)
            .frame(width: width)
            .background(RoundedRectangle(cornerRadius: 6).fill(Color(.systemBackground)))
            .shadow(color: .black.opacity(0.15), radius: 0, x: 0, y: 1)
        }
        .buttonStyle(.plain)
    }

    // MARK: - 其他

    private var fullAccessBanner: some View {
        placeholder("請到「設定 > 一般 > 鍵盤 > 鍵盤 > 剪貼簿鍵盤」\n開啟「允許完整取用」才能讀取剪貼簿")
    }

    private func placeholder(_ text: String) -> some View {
        Text(text)
            .font(.footnote)
            .foregroundColor(.secondary)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding()
    }

    private func pinSelection() {
        // 選取的全是置頂項目 → 取消置頂；否則全部置頂
        let chosen = store.items.filter { selection.contains($0.id) }
        let unpin = chosen.allSatisfy(\.isPinned)
        for item in chosen where item.isPinned == unpin {
            store.togglePin(item)
        }
        selection.removeAll()
        isEditing = false
    }

    private func flash(_ message: String) {
        withAnimation { toast = message }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
            withAnimation { toast = nil }
        }
    }
}
