import SwiftUI
import SafariServices

@MainActor @Observable
final class HomeModel {
    var feed: HomeFeed?
    var rooms: [LiveRoom] = []
    var error: String?
    var loading = false

    func load(force: Bool = false) async {
        if loading { return }
        if feed != nil && !force { return }
        loading = true
        defer { loading = false }
        do {
            if force { await MetaHTTP.shared.invalidate("\(AppConfig.api)/home?v=3") }
            feed = try await Catalog.home()
            error = nil
        } catch { if feed == nil { self.error = error.localizedDescription } }
        rooms = await Cloud.shared.liveRooms() ?? rooms
    }
}

struct HomeView: View {
    @Environment(AppModel.self) private var app
    @Environment(Router.self) private var router
    @State private var model = HomeModel()
    @State private var notices = false
    @State private var room: URL?

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 30) {
                if let feed = model.feed {
                    if !feed.heroes.isEmpty { HeroCarousel(heroes: feed.heroes) } else { Spacer().frame(height: 60) }
                    content(feed)
                } else if let error = model.error {
                    Spacer().frame(height: 80)
                    ErrorView(message: error) { Task { await model.load(force: true) } }
                } else {
                    Spacer().frame(height: 120)
                    LoadingView()
                }
            }
            .padding(.bottom, 30)
        }
        .ignoresSafeArea(edges: .top)
        .scrollIndicators(.hidden)
        .refreshable { await model.load(force: true); await app.syncLibrary() }
        .overlay(alignment: .top) { topBar }
        .toolbar(.hidden, for: .navigationBar)
        .task { await model.load() }
        .sheet(isPresented: $notices) { NavigationStack { NoticesView() } }
        .sheet(item: $room) { SafariView(url: $0).ignoresSafeArea() }
    }

    private var topBar: some View {
        HStack(spacing: 12) {
            Image("Logo").resizable().frame(width: 34, height: 34).clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
            Text("Better Anime").font(.headline.weight(.heavy)).foregroundStyle(.white)
            Spacer()
            Button { notices = true } label: {
                Image(systemName: "bell.fill").font(.system(size: 15, weight: .semibold)).foregroundStyle(.white)
                    .frame(width: 38, height: 38).glass(cornerRadius: 19)
            }
            Button { app.switchProfile() } label: { Avatar(url: app.current?.avatar ?? "", name: app.current?.name ?? "", size: 38) }
        }
        .padding(.horizontal, 20)
        .padding(.top, 6)
        .background(alignment: .top) {
            LinearGradient(colors: [.black.opacity(0.55), .clear], startPoint: .top, endPoint: .bottom)
                .frame(height: 120).ignoresSafeArea().allowsHitTesting(false)
        }
    }

    @ViewBuilder private func content(_ feed: HomeFeed) -> some View {
        let continuing = app.continueWatching
        if !continuing.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(title: "Continuar assistindo")
                Shelf(items: continuing) { e in
                    Button { play(e) } label: { ContinueCard(entry: e) }.buttonStyle(.plain)
                        .contextMenu {
                            NavigationLink(value: e.ref) { Label("Ver obra", systemImage: "info.circle") }
                            Button { app.hideFromContinue(e) } label: { Label("Tirar daqui", systemImage: "eye.slash") }
                        }
                }
            }
        }
        if !model.rooms.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    Circle().fill(Theme.live).frame(width: 9, height: 9)
                    Text("Ao vivo agora").font(.title3.weight(.bold)).foregroundStyle(.white)
                }.padding(.horizontal, 20)
                Shelf(items: model.rooms) { r in
                    Button { room = URL(string: "\(AppConfig.site)/sala/\(r.id)") } label: { RoomCard(room: r) }.buttonStyle(.plain)
                }
            }
        }
        if !feed.releases.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(title: "Lançamentos")
                Shelf(items: feed.releases) { r in
                    Button { playRelease(r) } label: { ReleaseCard(release: r) }.buttonStyle(.plain)
                        .contextMenu {
                            Button { openRelease(r) } label: { Label("Ver obra", systemImage: "info.circle") }
                        }
                }
            }
        }
        if !feed.popular.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(title: "Mais populares")
                Shelf(items: Array(feed.popular.enumerated()).map { RankItem(rank: $0.offset + 1, ref: $0.element) }) { item in
                    NavigationLink(value: item.ref) {
                        HStack(alignment: .bottom, spacing: -14) {
                            Text("\(item.rank)").font(.system(size: 76, weight: .black, design: .rounded))
                                .foregroundStyle(.clear).overlay(Text("\(item.rank)").font(.system(size: 76, weight: .black, design: .rounded))
                                    .foregroundStyle(LinearGradient(colors: [.white.opacity(0.9), .white.opacity(0.15)], startPoint: .top, endPoint: .bottom)))
                                .frame(minWidth: 44).offset(y: 12)
                            PosterCard(ref: item.ref, width: 112, showTitle: false)
                        }
                    }.buttonStyle(.plain)
                }
            }
        }
        ForEach(Array(feed.rows.enumerated()), id: \.offset) { _, row in
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(title: row.0)
                Shelf(items: row.1) { r in NavigationLink(value: r) { PosterCard(ref: r) }.buttonStyle(.plain) }
            }
        }
    }

    private func play(_ e: WatchEntry) {
        router.play = PlayRequest(ref: e.ref, episode: e.episode, startAt: e.duration > 0 && e.progress < 0.95 ? e.position : 0, language: e.language)
    }

    private func playRelease(_ r: Release) {
        Task {
            guard let ref = await Catalog.resolve(r.ref) else { app.show("Obra não encontrada"); return }
            let ep = Episode(number: r.episode, title: "", language: r.language, season: r.season,
                             episodeId: r.episodeId.matches(AppConfig.idPattern) ? r.episodeId : nil, image: r.still)
            router.play = PlayRequest(ref: ref, episode: ep)
        }
    }

    private func openRelease(_ r: Release) {
        Task { if let ref = await Catalog.resolve(r.ref) { router.homePath.append(ref) } }
    }
}

private struct RankItem: Identifiable { let rank: Int; let ref: CatalogRef; var id: String { ref.path } }

struct RoomCard: View {
    let room: LiveRoom
    var body: some View {
        ZStack(alignment: .bottomLeading) {
            RemoteImage(url: room.image, maxPixel: 600).frame(width: 230, height: 130)
            LinearGradient(colors: [.clear, .black.opacity(0.9)], startPoint: .top, endPoint: .bottom)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Pill(text: "AO VIVO", tint: Theme.live)
                    Label("\(room.people)", systemImage: "person.2.fill").font(.caption2.weight(.semibold)).foregroundStyle(.white)
                }
                Text(room.title).font(.footnote.weight(.semibold)).foregroundStyle(.white).lineLimit(1)
                HStack(spacing: 5) {
                    Avatar(url: room.ownerAvatar, name: room.ownerName, size: 16)
                    Text(room.ownerName).font(.caption2).foregroundStyle(Theme.dim).lineLimit(1)
                    if room.ownerVerified { Image(systemName: "checkmark.seal.fill").font(.caption2).foregroundStyle(Theme.accent) }
                    if !room.episodeLabel.isEmpty { Text("· " + room.episodeLabel).font(.caption2).foregroundStyle(Theme.dim).lineLimit(1) }
                }
            }
            .padding(10)
        }
        .frame(width: 230, height: 130)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

/// Destaques no topo da tela inicial, trocando sozinhos.
struct HeroCarousel: View {
    @Environment(AppModel.self) private var app
    @Environment(Router.self) private var router
    let heroes: [Hero]
    @State private var index = 0
    private let timer = Timer.publish(every: 6, on: .main, in: .common).autoconnect()

    var body: some View {
        GeometryReader { geo in
            let h = geo.size.height
            TabView(selection: $index) {
                ForEach(Array(heroes.enumerated()), id: \.offset) { i, hero in
                        ZStack(alignment: .bottomLeading) {
                            RemoteImage(url: hero.backdrop, maxPixel: 1400).frame(width: geo.size.width, height: h)
                                .contentShape(Rectangle())
                                .onTapGesture { router.homePath.append(hero.ref) }
                            LinearGradient(stops: [.init(color: .clear, location: 0.35), .init(color: Theme.bg.opacity(0.75), location: 0.75),
                                                   .init(color: Theme.bg, location: 1)], startPoint: .top, endPoint: .bottom)
                            VStack(alignment: .leading, spacing: 10) {
                                Text(hero.ref.title).font(.system(size: 30, weight: .heavy, design: .rounded)).foregroundStyle(.white)
                                    .lineLimit(2).shadow(radius: 8)
                                if !hero.alternative.isEmpty && hero.alternative != hero.ref.title {
                                    Text(hero.alternative).font(.subheadline).foregroundStyle(Theme.dim).lineLimit(1)
                                }
                                HStack(spacing: 10) {
                                    Button { router.homePath.append(hero.ref) } label: {
                                        Label("Assistir", systemImage: "play.fill").font(.headline)
                                            .padding(.horizontal, 20).frame(height: 44)
                                            .background(.white, in: Capsule()).foregroundStyle(.black)
                                    }
                                    Button { app.toggleFavorite(hero.ref) } label: {
                                        Image(systemName: app.isFavorite(hero.ref) ? "checkmark" : "plus").font(.headline)
                                            .frame(width: 44, height: 44).glass(cornerRadius: 22).foregroundStyle(.white)
                                    }
                                }
                            }
                            .padding(.horizontal, 20).padding(.bottom, 34)
                        }
                        .buttonStyle(.plain)
                        .tag(i)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .overlay(alignment: .bottom) {
                HStack(spacing: 6) {
                    ForEach(heroes.indices, id: \.self) { i in
                        Capsule().fill(i == index ? Color.white : Color.white.opacity(0.35)).frame(width: i == index ? 18 : 6, height: 6)
                    }
                }
                .animation(.snappy, value: index)
                .padding(.bottom, 12)
            }
            .onReceive(timer) { _ in withAnimation(.easeInOut(duration: 0.6)) { index = (index + 1) % max(1, heroes.count) } }
        }
        .frame(height: 500)
    }
}

struct SafariView: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> SFSafariViewController {
        let vc = SFSafariViewController(url: url)
        vc.preferredControlTintColor = UIColor(Theme.accent)
        vc.preferredBarTintColor = UIColor(Theme.bg)
        return vc
    }
    func updateUIViewController(_ vc: SFSafariViewController, context: Context) {}
}

extension URL: @retroactive Identifiable { public var id: String { absoluteString } }
