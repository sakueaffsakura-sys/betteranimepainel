import SwiftUI
import AVFoundation

@main
struct BetterAnimeApp: App {
    @State private var app = AppModel()
    @State private var router = Router()

    init() {
        // Som do vídeo mesmo com o iPhone no silencioso, e Picture in Picture.
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        let tab = UITabBarAppearance()
        tab.configureWithDefaultBackground()
        tab.backgroundEffect = UIBlurEffect(style: .systemChromeMaterialDark)
        UITabBar.appearance().standardAppearance = tab
        UITabBar.appearance().scrollEdgeAppearance = tab
        let nav = UINavigationBarAppearance()
        nav.configureWithTransparentBackground()
        nav.largeTitleTextAttributes = [.foregroundColor: UIColor.white]
        nav.titleTextAttributes = [.foregroundColor: UIColor.white]
        UINavigationBar.appearance().scrollEdgeAppearance = nav
        let blurred = UINavigationBarAppearance()
        blurred.configureWithDefaultBackground()
        blurred.backgroundEffect = UIBlurEffect(style: .systemChromeMaterialDark)
        blurred.largeTitleTextAttributes = [.foregroundColor: UIColor.white]
        blurred.titleTextAttributes = [.foregroundColor: UIColor.white]
        UINavigationBar.appearance().standardAppearance = blurred
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(app)
                .environment(router)
                .preferredColorScheme(.dark)
                .tint(Theme.accent)
        }
    }
}

/// Pedido para abrir o player (vale de qualquer aba).
struct PlayRequest: Identifiable, Equatable {
    var ref: CatalogRef
    var episode: Episode
    var episodes: [Episode] = []
    var startAt: Double = 0
    var language: String = ""
    var movie: Bool = false
    var id: String { ref.path + episode.id }
}

@MainActor @Observable
final class Router {
    var play: PlayRequest?
    var tab: Int = 0
    /// Obra aberta por fora da navegação normal (lançamento tocado, aviso, salas).
    var homePath = NavigationPath()

    func open(_ ref: CatalogRef) {
        tab = 0
        homePath.append(ref)
    }
}

struct RootView: View {
    @Environment(AppModel.self) private var app
    @Environment(Router.self) private var router
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        @Bindable var router = router
        ZStack {
            AppBackground()
            switch app.phase {
            case .loading:
                VStack(spacing: 18) {
                    Image("Logo").resizable().frame(width: 96, height: 96).clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                    ProgressView().tint(.white)
                }
            case .signedOut: LoginView().transition(.opacity)
            case .choosingProfile: ProfilePickerView().transition(.opacity.combined(with: .scale(scale: 1.04)))
            case .maintenance:
                ContentUnavailableView("Em manutenção", systemImage: "wrench.and.screwdriver",
                                       description: Text(app.config.maintenanceMessage.isEmpty ? "Voltamos em instantes." : app.config.maintenanceMessage))
            case .ready: MainTabs().transition(.opacity)
            }
        }
        .animation(.smooth(duration: 0.35), value: app.phase)
        .overlay(alignment: .bottom) {
            if let t = app.toast { ToastView(text: t).padding(.bottom, 96).transition(.move(edge: .bottom).combined(with: .opacity)) }
        }
        .animation(.spring(duration: 0.35), value: app.toast)
        .fullScreenCover(item: $router.play) { req in PlayerScreen(request: req) }
        .task { await app.start() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active, app.phase == .ready { Task { await app.syncLibrary() } }
        }
    }
}

struct MainTabs: View {
    @Environment(Router.self) private var router
    var body: some View {
        @Bindable var router = router
        TabView(selection: $router.tab) {
            NavigationStack(path: $router.homePath) { HomeView().withCatalogDestinations() }
                .tabItem { Label("Início", systemImage: "house.fill") }.tag(0)
            NavigationStack { ExploreView().withCatalogDestinations() }
                .tabItem { Label("Explorar", systemImage: "square.grid.2x2.fill") }.tag(1)
            NavigationStack { SearchView().withCatalogDestinations() }
                .tabItem { Label("Buscar", systemImage: "magnifyingglass") }.tag(2)
            NavigationStack { LibraryView().withCatalogDestinations() }
                .tabItem { Label("Minha lista", systemImage: "bookmark.fill") }.tag(3)
            NavigationStack { AccountView().withCatalogDestinations() }
                .tabItem { Label("Conta", systemImage: "person.crop.circle.fill") }.tag(4)
        }
    }
}

extension View {
    func withCatalogDestinations() -> some View {
        navigationDestination(for: CatalogRef.self) { DetailView(ref: $0) }
    }
}
