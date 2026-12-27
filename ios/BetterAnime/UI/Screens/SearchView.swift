import SwiftUI

struct SearchView: View {
    @State private var query = ""
    @State private var results: [SearchHit] = []
    @State private var next: Int?
    @State private var loading = false
    @State private var error: String?
    @State private var searched = ""
    @AppStorage("recent_searches") private var recentRaw = ""
    private let columns = [GridItem(.adaptive(minimum: 104, maximum: 150), spacing: 14)]

    private var recent: [String] { recentRaw.split(separator: "\n").map(String.init) }

    var body: some View {
        ScrollView {
            if query.trimmed.isEmpty {
                VStack(alignment: .leading, spacing: 14) {
                    if !recent.isEmpty {
                        HStack {
                            Text("Buscas recentes").font(.headline)
                            Spacer()
                            Button("Limpar") { recentRaw = "" }.font(.subheadline)
                        }
                        ForEach(recent, id: \.self) { r in
                            Button { query = r } label: {
                                HStack { Image(systemName: "clock.arrow.circlepath").foregroundStyle(Theme.faint); Text(r); Spacer(); Image(systemName: "arrow.up.left").foregroundStyle(Theme.faint) }
                                    .padding(.vertical, 6)
                            }.buttonStyle(.plain)
                            Divider().overlay(.white.opacity(0.08))
                        }
                    } else {
                        ContentUnavailableView("Encontre seu próximo anime", systemImage: "sparkle.magnifyingglass",
                                               description: Text("Pesquise pelo nome em português, inglês ou japonês."))
                            .padding(.top, 60)
                    }
                }
                .padding(20)
            } else {
                VStack(spacing: 16) {
                    if let error, results.isEmpty { ErrorView(message: error) { Task { await run(reset: true) } } }
                    else if !loading && results.isEmpty && searched == query.trimmed {
                        ContentUnavailableView.search(text: query)
                    }
                    LazyVGrid(columns: columns, spacing: 18) {
                        ForEach(results) { hit in
                            NavigationLink(value: hit.ref) {
                                GeometryReader { g in PosterCard(ref: hit.ref, width: g.size.width, badge: hit.audio == "Dublado" ? "DUB" : "") }
                                    .aspectRatio(0.52, contentMode: .fit)
                            }
                            .buttonStyle(.plain)
                            .simultaneousGesture(TapGesture().onEnded { remember(query) })
                            .onAppear { if hit.id == results.last?.id, next != nil { Task { await run(reset: false) } } }
                        }
                    }
                    if loading { ProgressView().tint(.white).padding() }
                }
                .padding(.horizontal, 20).padding(.top, 8)
            }
        }
        .scrollDismissesKeyboard(.immediately)
        .background(AppBackground())
        .navigationTitle("Buscar")
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Animes, filmes…")
        .onSubmit(of: .search) { remember(query) }
        .task(id: query) {
            // Espera a pessoa parar de digitar (meio segundo) antes de pesquisar.
            guard !query.trimmed.isEmpty else { results = []; return }
            try? await Task.sleep(nanoseconds: 450_000_000)
            guard !Task.isCancelled else { return }
            await run(reset: true)
        }
    }

    private func run(reset: Bool) async {
        let q = query.trimmed
        guard !q.isEmpty else { return }
        let page = reset ? 1 : (next ?? 0)
        guard page > 0, !(loading && !reset) else { return }
        loading = true
        defer { loading = false }
        do {
            let p = try await Catalog.search(q, page: page)
            guard q == query.trimmed else { return }
            if reset { results = p.items } else {
                var seen = Set(results.map(\.id)); results += p.items.filter { seen.insert($0.id).inserted }
            }
            next = p.nextPage; error = nil; searched = q
        } catch { if reset { results = [] }; self.error = error.localizedDescription; searched = q }
    }

    private func remember(_ q: String) {
        let t = q.trimmed
        guard !t.isEmpty else { return }
        recentRaw = ([t] + recent.filter { $0.caseInsensitiveCompare(t) != .orderedSame }).prefix(8).joined(separator: "\n")
    }
}
