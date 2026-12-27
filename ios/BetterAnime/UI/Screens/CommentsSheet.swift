import SwiftUI

struct CommentsSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let key: String
    let title: String
    @State private var comments: [Comment]?
    @State private var error: String?
    @State private var draft = ""
    @State private var spoiler = false
    @State private var replyTo: Comment?
    @State private var sending = false
    @State private var revealed = Set<Int>()
    @FocusState private var typing: Bool

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                List {
                    ForEach(roots) { c in
                        row(c, reply: false)
                        ForEach(replies(c)) { r in row(r, reply: true) }
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                .overlay {
                    if let error { ErrorView(message: error) { Task { await load() } } }
                    else if comments == nil { LoadingView() }
                    else if comments?.isEmpty == true {
                        ContentUnavailableView("Nenhum comentário ainda", systemImage: "bubble.left.and.bubble.right", description: Text("Seja o primeiro a comentar este episódio."))
                    }
                }
                composer
            }
            .background(AppBackground())
            .navigationTitle("Comentários")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { dismiss() } } }
            .task { await load() }
            .refreshable { await load() }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private var roots: [Comment] { (comments ?? []).filter { $0.parentId == nil } }
    private func replies(_ c: Comment) -> [Comment] { (comments ?? []).filter { $0.parentId == c.id }.sorted { ($0.createdAt ?? .distantPast) < ($1.createdAt ?? .distantPast) } }

    private func row(_ c: Comment, reply: Bool) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Avatar(url: c.avatar, name: c.author, size: reply ? 28 : 36)
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 5) {
                    Text(c.author).font(.subheadline.weight(.semibold))
                    if c.verified { Image(systemName: "checkmark.seal.fill").font(.caption).foregroundStyle(Theme.accent) }
                    if let at = c.createdAt { Text(at, style: .relative).font(.caption2).foregroundStyle(Theme.faint) }
                }
                Text(c.body).font(.subheadline).foregroundStyle(.white.opacity(0.9))
                    .blur(radius: c.spoiler && !revealed.contains(c.id) ? 6 : 0)
                    .overlay {
                        if c.spoiler && !revealed.contains(c.id) {
                            Button { withAnimation { _ = revealed.insert(c.id) } } label: { Label("Spoiler · toque para ver", systemImage: "eye").font(.caption.weight(.semibold)) }
                                .buttonStyle(.bordered).tint(.white)
                        }
                    }
                HStack(spacing: 18) {
                    Button { like(c) } label: { Label("\(c.likes)", systemImage: c.liked ? "heart.fill" : "heart").foregroundStyle(c.liked ? .pink : Theme.dim) }
                    if !reply { Button { replyTo = c; typing = true } label: { Text("Responder").foregroundStyle(Theme.dim) } }
                    if c.userId == app.user?.id {
                        Button(role: .destructive) { remove(c) } label: { Image(systemName: "trash").foregroundStyle(Theme.faint) }
                    }
                }
                .font(.caption.weight(.medium)).buttonStyle(.plain)
            }
        }
        .padding(.leading, reply ? 40 : 0)
        .listRowBackground(Color.clear)
        .listRowSeparator(reply ? .hidden : .visible)
    }

    private var composer: some View {
        VStack(spacing: 8) {
            if let replyTo {
                HStack {
                    Text("Respondendo \(replyTo.author)").font(.caption).foregroundStyle(Theme.dim)
                    Spacer()
                    Button { self.replyTo = nil } label: { Image(systemName: "xmark.circle.fill") }.foregroundStyle(Theme.faint)
                }
            }
            HStack(alignment: .bottom, spacing: 10) {
                Button { spoiler.toggle(); Haptics.tap() } label: {
                    Image(systemName: spoiler ? "eye.slash.fill" : "eye.slash").foregroundStyle(spoiler ? .orange : Theme.faint)
                }
                .accessibilityLabel("Marcar como spoiler")
                TextField(replyTo == nil ? "Escreva um comentário…" : "Escreva sua resposta…", text: $draft, axis: .vertical)
                    .lineLimit(1...4).focused($typing)
                    .padding(.horizontal, 14).padding(.vertical, 10).glass(cornerRadius: 20)
                Button { send() } label: {
                    Image(systemName: "arrow.up.circle.fill").font(.system(size: 32)).foregroundStyle(draft.trimmed.isEmpty ? Theme.faint : Theme.accent)
                }
                .disabled(draft.trimmed.isEmpty || sending)
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 10)
        .background(.ultraThinMaterial)
    }

    private func load() async {
        do { comments = try await Cloud.shared.comments(key: key); error = nil } catch { self.error = error.localizedDescription }
    }
    private func send() {
        sending = true
        let body = String(draft.trimmed.prefix(500)), parent = replyTo?.id, sp = spoiler
        Task {
            do {
                try await Cloud.shared.postComment(key: key, body: body, parent: parent, spoiler: sp)
                draft = ""; replyTo = nil; spoiler = false; typing = false
                await load()
                Haptics.success()
            } catch { app.show(error.localizedDescription) }
            sending = false
        }
    }
    private func like(_ c: Comment) {
        Haptics.tap()
        Task {
            if let r = try? await Cloud.shared.toggleLike(c.id), let i = comments?.firstIndex(where: { $0.id == c.id }) {
                comments?[i].liked = r.0; comments?[i].likes = r.1
            }
        }
    }
    private func remove(_ c: Comment) {
        Task { try? await Cloud.shared.deleteComment(c.id); await load() }
    }
}
