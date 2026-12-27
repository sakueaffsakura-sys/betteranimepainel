import SwiftUI

@MainActor @Observable
final class DetailModel {
    var detail: AnimeDetail?
    var error: String?
    var season = 1

    func load(_ ref: CatalogRef, fresh: Bool = false) async {
        do {
            let d = try await Catalog.detail(ref, fresh: fresh)
            detail = d
            if !d.seasons.contains(season) { season = d.seasons.first ?? 1 }
            error = nil
        } catch { if detail == nil { self.error = error.localizedDescription } }
    }
}

struct DetailView: View {
    @Environment(AppModel.self) private var app
    @Environment(Router.self) private var router
    let ref: CatalogRef
    @State private var model = DetailModel()
    @State private var query = ""
    @State private var newestFirst = false
    @State private var fullSynopsis = false
    @State private var commentsFor: Episode?
    @State private var chosenSeason = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header
                if let d = model.detail {
                    info(d).padding(.horizontal, 20).padding(.top, -70)
                    episodes(d).padding(.top, 26)
                } else if let e = model.error {
                    ErrorView(message: e) { Task { await model.load(ref, fresh: true) } }.padding(.top, 40)
                } else {
                    LoadingView().padding(.top, 20)
                }
            }
            .padding(.bottom, 40)
        }
        .ignoresSafeArea(edges: .top)
        .background(AppBackground())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                if let u = URL(string: AppConfig.site + ref.path) {
                    ShareLink(item: u, subject: Text(ref.title)) { Image(systemName: "square.and.arrow.up") }
                }
                Button { app.toggleFavorite(model.detail?.ref ?? ref); Haptics.tap() } label: {
                    Image(systemName: app.isFavorite(ref) ? "bookmark.fill" : "bookmark")
                }
            }
        }
        .refreshable { await model.load(ref, fresh: true) }
        .task {
            if let e = app.entry(for: ref), !chosenSeason { model.season = e.episode.season }
            await model.load(ref)
        }
        .sheet(item: $commentsFor) { ep in CommentsSheet(key: "\(ref.path):\(ep.season):\(ep.number)", title: "\(ref.title) · \(ep.label)") }
    }

    // MARK: Cabeçalho com a imagem que estica ao puxar

    private var header: some View {
        GeometryReader { g in
            let y = g.frame(in: .scrollView).minY
            let pull = max(0, y)
            ZStack {
                RemoteImage(url: model.detail?.poster ?? ref.image, maxPixel: 1400)
                    .frame(width: g.size.width, height: 340 + pull)
                    .blur(radius: model.detail?.poster == model.detail?.ref.image ? 18 : 0)
                LinearGradient(stops: [.init(color: .black.opacity(0.25), location: 0), .init(color: .clear, location: 0.35),
                                       .init(color: Theme.bg.opacity(0.85), location: 0.8), .init(color: Theme.bg, location: 1)],
                               startPoint: .top, endPoint: .bottom)
            }
            .frame(width: g.size.width, height: 340 + pull)
            .offset(y: -pull)
        }
        .frame(height: 340)
    }

    private func info(_ d: AnimeDetail) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .bottom, spacing: 16) {
                RemoteImage(url: d.ref.image.isEmpty ? ref.image : d.ref.image, maxPixel: 500)
                    .frame(width: 112, height: 168)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(.white.opacity(0.1)))
                    .shadow(color: .black.opacity(0.5), radius: 14, y: 8)
                VStack(alignment: .leading, spacing: 8) {
                    Text(d.ref.title).font(.title2.weight(.heavy)).foregroundStyle(.white).lineLimit(3)
                    HStack(spacing: 6) {
                        if !d.year.isEmpty { Pill(text: d.year) }
                        Pill(text: d.age == 0 ? "Livre" : "\(d.age)+", tint: d.age >= 16 ? .red.opacity(0.7) : .white.opacity(0.14))
                        if d.movie { Pill(text: d.runtime.isEmpty ? "Filme" : "Filme · \(d.runtime)") }
                        else { Pill(text: "\(d.episodes.count) ep.") }
                    }
                }
            }

            playButton(d)

            HStack(spacing: 10) {
                action(app.isFavorite(ref) ? "Na lista" : "Minha lista", app.isFavorite(ref) ? "checkmark" : "plus") { app.toggleFavorite(d.ref) }
                action(app.isCompleted(ref) ? "Concluído" : "Marcar concluído", app.isCompleted(ref) ? "checkmark.circle.fill" : "checkmark.circle") { app.toggleCompleted(d.ref) }
                if let u = URL(string: AppConfig.site + ref.path) {
                    ShareLink(item: u) {
                        VStack(spacing: 6) { Image(systemName: "paperplane").font(.title3); Text("Enviar").font(.caption) }
                            .frame(maxWidth: .infinity).frame(height: 62).glass(cornerRadius: 16).foregroundStyle(.white)
                    }
                }
            }

            if !d.synopsis.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text(d.synopsis).font(.subheadline).foregroundStyle(Theme.dim).lineLimit(fullSynopsis ? nil : 4)
                    Button(fullSynopsis ? "Mostrar menos" : "Mostrar mais") { withAnimation(.snappy) { fullSynopsis.toggle() } }
                        .font(.footnote.weight(.semibold))
                }
            }
            if !d.genres.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) { ForEach(d.genres, id: \.self) { g in Text(g).font(.caption.weight(.medium)).padding(.horizontal, 12).padding(.vertical, 7).glass(cornerRadius: 14) } }
                }
            }
        }
    }

    private func action(_ title: String, _ icon: String, _ run: @escaping () -> Void) -> some View {
        Button { run(); Haptics.tap() } label: {
            VStack(spacing: 6) { Image(systemName: icon).font(.title3).contentTransition(.symbolEffect(.replace)); Text(title).font(.caption).lineLimit(1) }
                .frame(maxWidth: .infinity).frame(height: 62).glass(cornerRadius: 16).foregroundStyle(.white)
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder private func playButton(_ d: AnimeDetail) -> some View {
        let entry = app.entry(for: ref)
        let resume = entry.flatMap { e in d.episodes.first { $0.season == e.episode.season && $0.number == e.episode.number } }
        let first = d.episodes.first { $0.season == model.season } ?? d.episodes.first
        if let target = resume ?? first {
            Button {
                let start = (resume != nil && (entry?.progress ?? 0) < 0.95) ? (entry?.position ?? 0) : 0
                router.play = PlayRequest(ref: d.ref, episode: target, episodes: d.episodes.filter { $0.season == target.season },
                                          startAt: start, language: entry?.language ?? "", movie: d.movie)
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: "play.fill")
                    if resume != nil, let e = entry {
                        Text(d.movie ? "Continuar" : "Continuar · \(e.episode.season > 1 ? "T\(e.episode.season) " : "")E\(e.episode.number)")
                    } else { Text(d.movie ? "Assistir filme" : "Assistir") }
                }
                .font(.headline).frame(maxWidth: .infinity).frame(height: 52)
                .background(.white, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .foregroundStyle(.black)
                .overlay(alignment: .bottomLeading) {
                    if resume != nil, let p = entry?.progress, p > 0 {
                        GeometryReader { g in Capsule().fill(Theme.accent).frame(width: g.size.width * p, height: 3).offset(y: g.size.height - 3) }
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                }
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: Episódios

    @ViewBuilder private func episodes(_ d: AnimeDetail) -> some View {
        let all = d.episodes.filter { $0.season == model.season }
        let q = query.trimmed.folded
        let filtered = q.isEmpty ? all : all.filter { String(format: "%02d", $0.number).contains(q) || String($0.number) == q || $0.title.folded.contains(q) }
        let list = newestFirst ? Array(filtered.reversed()) : filtered
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                if d.seasons.count > 1 {
                    Menu {
                        Picker("Temporada", selection: Binding(get: { model.season }, set: { model.season = $0; chosenSeason = true })) {
                            ForEach(d.seasons, id: \.self) { Text("Temporada \($0)").tag($0) }
                        }
                    } label: {
                        HStack(spacing: 6) { Text("Temporada \(model.season)").font(.headline); Image(systemName: "chevron.down").font(.caption.weight(.bold)) }
                            .padding(.horizontal, 14).frame(height: 38).glass(cornerRadius: 19).foregroundStyle(.white)
                    }
                } else {
                    Text(d.movie ? "Filme" : "Episódios").font(.title3.weight(.bold)).foregroundStyle(.white)
                }
                Spacer()
                if all.count > 1 {
                    Button { withAnimation(.snappy) { newestFirst.toggle() } } label: {
                        Image(systemName: newestFirst ? "arrow.up.arrow.down.circle.fill" : "arrow.up.arrow.down.circle").font(.title2)
                    }
                    .accessibilityLabel(newestFirst ? "Mais novos primeiro" : "Mais antigos primeiro")
                }
            }
            .padding(.horizontal, 20)

            if all.count > 12 {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").foregroundStyle(Theme.faint)
                    TextField("Pesquisar episódio", text: $query).keyboardType(.numbersAndPunctuation).submitLabel(.search)
                    if !query.isEmpty { Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.faint) } }
                }
                .padding(.horizontal, 14).frame(height: 42).glass(cornerRadius: 14)
                .padding(.horizontal, 20)
            }

            if list.isEmpty {
                Text(all.isEmpty ? "Nenhum episódio disponível nesta temporada." : "Nenhum episódio com \"\(query)\".")
                    .font(.subheadline).foregroundStyle(Theme.dim).frame(maxWidth: .infinity).padding(.vertical, 30)
            }
            LazyVStack(spacing: 10) {
                ForEach(list) { ep in
                    EpisodeRow(ref: d.ref, episode: ep, fallbackImage: d.ref.image) {
                        let entry = app.entry(for: ref)
                        let same = entry?.episode.season == ep.season && entry?.episode.number == ep.number
                        router.play = PlayRequest(ref: d.ref, episode: ep, episodes: all, startAt: same && (entry?.progress ?? 0) < 0.95 ? (entry?.position ?? 0) : 0,
                                                  language: entry?.language ?? "", movie: d.movie)
                    } onComments: { commentsFor = ep }
                }
            }
            .padding(.horizontal, 16)
        }
    }
}

struct EpisodeRow: View {
    @Environment(AppModel.self) private var app
    let ref: CatalogRef
    let episode: Episode
    var fallbackImage: String
    let onPlay: () -> Void
    let onComments: () -> Void

    var body: some View {
        let watched = app.isWatched(ref, episode)
        let entry = app.entry(for: ref)
        let current = entry?.episode.season == episode.season && entry?.episode.number == episode.number
        Button(action: onPlay) {
            HStack(spacing: 14) {
                ZStack {
                    RemoteImage(url: episode.image.isEmpty ? fallbackImage : episode.image, maxPixel: 400)
                    Color.black.opacity(0.25)
                    Image(systemName: "play.fill").font(.callout).foregroundStyle(.white).frame(width: 32, height: 32).glass(cornerRadius: 16)
                }
                .frame(width: 128, height: 72)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .overlay(alignment: .bottom) {
                    if current, let p = entry?.progress, p > 0 {
                        GeometryReader { g in
                            VStack { Spacer(); Rectangle().fill(Theme.accent).frame(width: g.size.width * p, height: 3).frame(maxWidth: .infinity, alignment: .leading) }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(String(format: "Episódio %02d", episode.number)).font(.subheadline.weight(.semibold)).foregroundStyle(watched ? Theme.dim : .white)
                    if !episode.title.isEmpty { Text(episode.title).font(.caption).foregroundStyle(Theme.dim).lineLimit(2) }
                    if !episode.language.isEmpty { Text(episode.language).font(.caption2).foregroundStyle(Theme.faint) }
                }
                Spacer(minLength: 4)
                Button { app.toggleWatched(ref, episode); Haptics.tap() } label: {
                    Image(systemName: watched ? "checkmark.circle.fill" : "circle").font(.title3)
                        .foregroundStyle(watched ? Theme.accent : Theme.faint).contentTransition(.symbolEffect(.replace))
                }
                .buttonStyle(.plain)
            }
            .padding(8)
            .card(16)
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button(action: onPlay) { Label("Assistir", systemImage: "play.fill") }
            Button { app.toggleWatched(ref, episode) } label: { Label(watched ? "Marcar como não visto" : "Marcar como visto", systemImage: watched ? "eye.slash" : "eye") }
            Button(action: onComments) { Label("Comentários", systemImage: "bubble.left.and.bubble.right") }
        }
    }
}
