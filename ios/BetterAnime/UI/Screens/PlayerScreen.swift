import SwiftUI
import AVKit
import WebKit

@MainActor @Observable
final class PlayerModel: NSObject, AVPictureInPictureControllerDelegate {
    let player = AVPlayer()
    let ref: CatalogRef
    var episode: Episode
    var episodes: [Episode]
    var movie: Bool
    var info: EpisodeInfo?
    var source: MediaSource?
    var error: String?
    var loading = true
    var playing = false
    var buffering = false
    var time: Double = 0
    var duration: Double = 0
    var ended = false
    var rate: Float = 1
    var pipPossible = false
    @ObservationIgnored var pip: AVPictureInPictureController?
    @ObservationIgnored private var timeObserver: Any?
    @ObservationIgnored private var observers: [NSKeyValueObservation] = []
    @ObservationIgnored private var endObserver: NSObjectProtocol?
    @ObservationIgnored private var lastSave = Date.distantPast
    @ObservationIgnored var onProgress: ((CatalogRef, Episode, String, Double, Double) -> Void)?

    init(request: PlayRequest) {
        ref = request.ref; episode = request.episode; episodes = request.episodes; movie = request.movie
        super.init()
        player.allowsExternalPlayback = true
        timeObserver = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] t in
            MainActor.assumeIsolated { self?.tick(t.seconds) }
        }
        observers.append(player.observe(\.timeControlStatus, options: [.new]) { [weak self] p, _ in
            let status = p.timeControlStatus
            Task { @MainActor in
                self?.playing = status == .playing
                self?.buffering = status == .waitingToPlayAtSpecifiedRate
            }
        })
    }

    func tearDown() {
        save(force: true)
        player.pause()
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        timeObserver = nil
        observers.removeAll()
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
    }

    var nextEpisode: Episode? {
        if let i = episodes.firstIndex(where: { $0.number == episode.number && $0.season == episode.season }), i + 1 < episodes.count { return episodes[i + 1] }
        return info?.next
    }
    var previousEpisode: Episode? {
        if let i = episodes.firstIndex(where: { $0.number == episode.number && $0.season == episode.season }), i > 0 { return episodes[i - 1] }
        return nil
    }
    var title: String { movie ? ref.title : "\(ref.title) · \(episode.season > 1 ? "T\(episode.season) " : "")E\(episode.number)" }

    func load(startAt: Double, language: String) async {
        loading = true; error = nil; ended = false; info = nil; source = nil
        do {
            let i = try await Playback.load(ref: ref, episode: episode)
            info = i
            let pref = language.isEmpty ? (UserDefaults.standard.string(forKey: "preferred_language") ?? "") : language
            let pick = i.sources.first { !$0.embed && $0.language == pref } ?? i.sources.first { !$0.embed } ?? i.sources.first
            if let pick { play(pick, at: startAt) }
        } catch { self.error = error.localizedDescription }
        loading = false
    }

    func play(_ s: MediaSource, at start: Double) {
        source = s
        UserDefaults.standard.set(s.language, forKey: "preferred_language")
        guard !s.embed else { player.pause(); return }
        let asset = AVURLAsset(url: s.url, options: ["AVURLAssetHTTPHeaderFieldsKey": ["User-Agent": "BetterAnime/53 (iOS)"]])
        let item = AVPlayerItem(asset: asset)
        item.preferredForwardBufferDuration = 30
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated { self?.ended = true; self?.save(force: true) }
        }
        observers.append(item.observe(\.status, options: [.new]) { [weak self] it, _ in
            let failed = it.status == .failed
            let message = it.error?.localizedDescription
            Task { @MainActor in if failed { self?.error = "O vídeo não abriu (\(message ?? "erro desconhecido")). Tente outro idioma ou de novo em instantes." } }
        })
        player.replaceCurrentItem(with: item)
        if start > 5 { player.seek(to: CMTime(seconds: start, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero) }
        player.playImmediately(atRate: rate)
    }

    func switchLanguage(_ s: MediaSource) {
        let at = time
        play(s, at: at)
    }

    private func tick(_ t: Double) {
        guard t.isFinite else { return }
        time = t
        if let d = player.currentItem?.duration.seconds, d.isFinite, d > 0 { duration = d }
        save(force: false)
    }

    func save(force: Bool) {
        guard let s = source, !s.embed, duration > 0, time > 3 else { return }
        if !force && Date().timeIntervalSince(lastSave) < 5 { return }
        lastSave = Date()
        onProgress?(ref, episode, s.language, time, duration)
    }

    func toggle() { playing ? player.pause() : player.playImmediately(atRate: rate); Haptics.tap() }
    func seek(_ t: Double) {
        let target = max(0, min(duration > 0 ? duration - 1 : t, t))
        time = target
        player.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
    }
    func skip(_ by: Double) { seek(time + by) }
    func setRate(_ r: Float) { rate = r; if playing { player.rate = r } }

    var showSkipIntro: Bool {
        guard let intro = source?.intro else { return false }
        return intro.contains(time) && time < intro.upperBound - 2
    }
    func skipIntro() { if let intro = source?.intro { seek(intro.upperBound) } }

    func go(to ep: Episode) async {
        save(force: true)
        episode = ep
        time = 0; duration = 0
        await load(startAt: 0, language: source?.language ?? "")
    }

    // Picture in Picture
    func attach(_ layer: AVPlayerLayer) {
        guard pip == nil, AVPictureInPictureController.isPictureInPictureSupported() else { return }
        let c = AVPictureInPictureController(playerLayer: layer)
        c?.canStartPictureInPictureAutomaticallyFromInline = true
        c?.delegate = self
        pip = c
        pipPossible = c != nil
    }
    func startPip() { pip?.startPictureInPicture() }
}

final class PlayerLayerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}

struct VideoSurface: UIViewRepresentable {
    let model: PlayerModel
    var fill: Bool
    func makeUIView(context: Context) -> PlayerLayerView {
        let v = PlayerLayerView()
        v.backgroundColor = .black
        v.playerLayer.player = model.player
        v.playerLayer.videoGravity = fill ? .resizeAspectFill : .resizeAspect
        model.attach(v.playerLayer)
        return v
    }
    func updateUIView(_ v: PlayerLayerView, context: Context) {
        v.playerLayer.videoGravity = fill ? .resizeAspectFill : .resizeAspect
    }
}

struct AirPlayButton: UIViewRepresentable {
    func makeUIView(context: Context) -> AVRoutePickerView {
        let v = AVRoutePickerView()
        v.tintColor = .white
        v.activeTintColor = UIColor(Theme.accent)
        v.prioritizesVideoDevices = true
        return v
    }
    func updateUIView(_ uiView: AVRoutePickerView, context: Context) {}
}

struct PlayerScreen: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let request: PlayRequest
    @State private var model: PlayerModel
    @State private var controls = true
    @State private var hideTask: Task<Void, Never>?
    @State private var scrubbing = false
    @State private var scrubValue: Double = 0
    @State private var fill = false
    @State private var comments = false
    @State private var report = false
    @State private var countdown = 8
    @State private var skipFlash: (Bool, Int)?

    init(request: PlayRequest) {
        self.request = request
        _model = State(initialValue: PlayerModel(request: request))
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if let s = model.source, s.embed {
                EmbedPlayer(url: s.url).ignoresSafeArea()
            } else {
                VideoSurface(model: model, fill: fill).ignoresSafeArea()
                    .overlay {
                        HStack(spacing: 0) {
                            Color.clear.contentShape(Rectangle())
                                .onTapGesture(count: 2) { doubleTap(-10) }.onTapGesture { toggleControls() }
                            Color.clear.contentShape(Rectangle())
                                .onTapGesture(count: 2) { doubleTap(10) }.onTapGesture { toggleControls() }
                        }
                    }
            }
            if let flash = skipFlash {
                HStack {
                    if !flash.0 { Spacer() }
                    Label(flash.0 ? "+\(flash.1)s" : "−\(flash.1)s", systemImage: flash.0 ? "goforward" : "gobackward")
                        .font(.headline).foregroundStyle(.white).padding(16).glass(cornerRadius: 30)
                    if flash.0 { Spacer() }
                }
                .padding(.horizontal, 60).allowsHitTesting(false).transition(.opacity)
            }
            if model.loading || model.buffering { ProgressView().controlSize(.large).tint(.white).allowsHitTesting(false) }
            if let e = model.error { errorCard(e) }
            if controls || model.source?.embed == true { overlay.transition(.opacity) }
            bottomBadges
            if model.ended, let next = model.nextEpisode { nextCard(next) }
        }
        .statusBarHidden(!controls)
        .persistentSystemOverlays(.hidden)
        .preferredColorScheme(.dark)
        .task {
            model.onProgress = { ref, ep, lang, t, d in app.record(ref: ref, episode: ep, language: lang, position: t, duration: d) }
            rotate(landscape: true)
            await model.load(startAt: request.startAt, language: request.language)
            scheduleHide()
        }
        .onDisappear { model.tearDown(); rotate(landscape: false) }
        .onChange(of: model.ended) { _, ended in if ended { startCountdown() } }
        .sheet(isPresented: $comments) {
            CommentsSheet(key: "\(model.ref.path):\(model.episode.season):\(model.episode.number)", title: model.title)
        }
        .confirmationDialog("O que está errado?", isPresented: $report, titleVisibility: .visible) {
            ForEach(["Vídeo não carrega", "Áudio ou legenda errados", "Episódio errado", "Qualidade ruim", "Outro problema"], id: \.self) { reason in
                Button(reason) { send(report: reason) }
            }
        }
    }

    // MARK: Controles

    private var overlay: some View {
        ZStack {
            LinearGradient(colors: [.black.opacity(0.7), .clear, .clear, .black.opacity(0.75)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea().allowsHitTesting(false)
            VStack {
                HStack(spacing: 12) {
                    circleButton("xmark") { model.save(force: true); dismiss() }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(model.ref.title).font(.headline).lineLimit(1)
                        if !model.movie {
                            Text("\(model.episode.season > 1 ? "Temporada \(model.episode.season) · " : "")Episódio \(model.episode.number)\(model.info?.title.isEmpty == false ? " · \(model.info!.title)" : "")")
                                .font(.caption).foregroundStyle(Theme.dim).lineLimit(1)
                        }
                    }
                    Spacer()
                    if let info = model.info, info.sources.count > 1 {
                        Menu {
                            ForEach(info.sources) { s in
                                Button { model.switchLanguage(s) } label: {
                                    if s.id == model.source?.id { Label(s.language + (s.embed ? " (player externo)" : ""), systemImage: "checkmark") }
                                    else { Text(s.language + (s.embed ? " (player externo)" : "")) }
                                }
                            }
                        } label: {
                            Label(model.source?.language ?? "Idioma", systemImage: "captions.bubble").font(.subheadline.weight(.semibold))
                                .padding(.horizontal, 12).frame(height: 38).glass(cornerRadius: 19)
                        }
                    }
                    AirPlayButton().frame(width: 38, height: 38).glass(cornerRadius: 19)
                    if model.pipPossible { circleButton("pip.enter") { model.startPip() } }
                    Menu {
                        Menu("Velocidade") {
                            ForEach([0.5, 0.75, 1.0, 1.25, 1.5, 2.0], id: \.self) { r in
                                Button { model.setRate(Float(r)) } label: {
                                    if Float(r) == model.rate { Label(r == 1 ? "Normal" : r.formatted() + "x", systemImage: "checkmark") }
                                    else { Text(r == 1 ? "Normal" : r.formatted() + "x") }
                                }
                            }
                        }
                        Button { fill.toggle() } label: { Label(fill ? "Ajustar à tela" : "Preencher a tela", systemImage: fill ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right") }
                        Button { comments = true } label: { Label("Comentários", systemImage: "bubble.left.and.bubble.right") }
                        Button { report = true } label: { Label("Reportar problema", systemImage: "exclamationmark.bubble") }
                    } label: {
                        Image(systemName: "ellipsis").font(.headline).frame(width: 38, height: 38).glass(cornerRadius: 19)
                    }
                }
                .foregroundStyle(.white)
                .padding(.horizontal, 16).padding(.top, 8)

                Spacer()

                if model.source?.embed != true {
                    HStack(spacing: 54) {
                        if model.previousEpisode != nil {
                            bigButton("backward.end.fill", 22) { Task { if let p = model.previousEpisode { await model.go(to: p) } } }
                        }
                        bigButton("gobackward.10", 30) { model.skip(-10); scheduleHide() }
                        bigButton(model.playing ? "pause.fill" : "play.fill", 44) { model.toggle(); scheduleHide() }
                            .contentTransition(.symbolEffect(.replace))
                        bigButton("goforward.10", 30) { model.skip(10); scheduleHide() }
                        if model.nextEpisode != nil {
                            bigButton("forward.end.fill", 22) { Task { if let n = model.nextEpisode { await model.go(to: n) } } }
                        }
                    }
                    Spacer()
                    scrubber.padding(.horizontal, 20).padding(.bottom, 14)
                }
            }
        }
    }

    private var scrubber: some View {
        VStack(spacing: 6) {
            Slider(value: Binding(get: { scrubbing ? scrubValue : model.time }, set: { scrubValue = $0 }),
                   in: 0...max(1, model.duration)) { editing in
                scrubbing = editing
                if editing { hideTask?.cancel(); scrubValue = model.time } else { model.seek(scrubValue); scheduleHide() }
            }
            .tint(Theme.accent)
            HStack {
                Text((scrubbing ? scrubValue : model.time).clock)
                Spacer()
                Text("-" + max(0, model.duration - (scrubbing ? scrubValue : model.time)).clock)
            }
            .font(.caption.monospacedDigit()).foregroundStyle(Theme.dim)
        }
        .padding(.horizontal, 14).padding(.vertical, 10)
        .glass(cornerRadius: 20)
    }

    @ViewBuilder private var bottomBadges: some View {
        VStack {
            Spacer()
            HStack {
                if let note = model.source?.note, !note.isEmpty {
                    Label(note, systemImage: "icloud.and.arrow.up").font(.caption).padding(10).glass(cornerRadius: 14)
                }
                Spacer()
                if model.showSkipIntro {
                    Button { model.skipIntro() } label: {
                        Label("Pular abertura", systemImage: "forward.fill").font(.subheadline.weight(.semibold))
                            .padding(.horizontal, 16).frame(height: 44).background(.white, in: Capsule()).foregroundStyle(.black)
                    }
                    .transition(.move(edge: .trailing).combined(with: .opacity))
                }
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 24).padding(.bottom, controls ? 110 : 30)
        }
        .animation(.snappy, value: model.showSkipIntro)
        .animation(.snappy, value: controls)
    }

    private func nextCard(_ next: Episode) -> some View {
        VStack {
            Spacer()
            HStack {
                Spacer()
                VStack(alignment: .leading, spacing: 10) {
                    Text("Próximo episódio em \(countdown)s").font(.caption).foregroundStyle(Theme.dim)
                    Text("Episódio \(next.number)\(next.title.isEmpty ? "" : " · \(next.title)")").font(.headline).lineLimit(2)
                    HStack {
                        Button("Assistir agora") { Task { await model.go(to: next) } }.buttonStyle(.borderedProminent).tint(.white).foregroundStyle(.black)
                        Button("Cancelar") { model.ended = false }.buttonStyle(.bordered).tint(.white)
                    }
                }
                .foregroundStyle(.white).padding(18).frame(maxWidth: 340).glass(cornerRadius: 22)
            }
            .padding(24)
        }
    }

    private func errorCard(_ e: String) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle.fill").font(.largeTitle).foregroundStyle(.orange)
            Text(e).multilineTextAlignment(.center).font(.subheadline)
            HStack {
                Button("Tentar de novo") { Task { await model.load(startAt: model.time, language: model.source?.language ?? "") } }
                    .buttonStyle(.borderedProminent).tint(Theme.accent)
                Button("Fechar") { dismiss() }.buttonStyle(.bordered).tint(.white)
            }
        }
        .foregroundStyle(.white).padding(24).frame(maxWidth: 380).glass(cornerRadius: 24)
    }

    private func circleButton(_ icon: String, _ run: @escaping () -> Void) -> some View {
        Button(action: run) { Image(systemName: icon).font(.headline).frame(width: 38, height: 38).glass(cornerRadius: 19) }
            .buttonStyle(.plain).foregroundStyle(.white)
    }
    private func bigButton(_ icon: String, _ size: CGFloat, _ run: @escaping () -> Void) -> some View {
        Button(action: run) { Image(systemName: icon).font(.system(size: size, weight: .semibold)).frame(width: size + 30, height: size + 30) }
            .buttonStyle(.plain).foregroundStyle(.white).shadow(radius: 6)
    }

    // MARK: Ações

    private func toggleControls() {
        withAnimation(.easeInOut(duration: 0.2)) { controls.toggle() }
        if controls { scheduleHide() }
    }
    private func scheduleHide() {
        hideTask?.cancel()
        hideTask = Task {
            try? await Task.sleep(nanoseconds: 3_500_000_000)
            guard !Task.isCancelled, model.playing, !scrubbing else { return }
            withAnimation(.easeInOut(duration: 0.3)) { controls = false }
        }
    }
    private func doubleTap(_ by: Double) {
        model.skip(by)
        Haptics.tap()
        withAnimation(.snappy) { skipFlash = (by > 0, Int(abs(by))) }
        Task { try? await Task.sleep(nanoseconds: 700_000_000); withAnimation { skipFlash = nil } }
    }
    private func startCountdown() {
        countdown = 8
        Task {
            while countdown > 0 && model.ended {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                countdown -= 1
            }
            if model.ended, let n = model.nextEpisode { await model.go(to: n) }
        }
    }
    private func send(report reason: String) {
        let m = model
        Task {
            do {
                try await Cloud.shared.reportEpisode(key: "\(m.ref.path):\(m.episode.season):\(m.episode.number)", path: m.ref.path, title: m.ref.title,
                                                     label: m.movie ? "Filme" : "Episódio \(m.episode.number)", reason: reason,
                                                     details: "iOS · \(m.source?.language ?? "") · \(Int(m.time))s")
                app.show("Obrigado! O problema foi enviado.")
            } catch { app.show(error.localizedDescription) }
        }
    }
    private func rotate(landscape: Bool) {
        guard UIDevice.current.userInterfaceIdiom == .phone,
              let scene = UIApplication.shared.connectedScenes.first(where: { $0.activationState == .foregroundActive }) as? UIWindowScene else { return }
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: landscape ? .landscape : .portrait)) { _ in }
        scene.keyWindow?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
    }
}

/// Player de outro site cadastrado no painel (tipo "embed").
struct EmbedPlayer: UIViewRepresentable {
    let url: URL
    func makeUIView(context: Context) -> WKWebView {
        let c = WKWebViewConfiguration()
        c.allowsInlineMediaPlayback = true
        c.mediaTypesRequiringUserActionForPlayback = []
        c.allowsPictureInPictureMediaPlayback = true
        let w = WKWebView(frame: .zero, configuration: c)
        w.isOpaque = false
        w.backgroundColor = .black
        w.scrollView.isScrollEnabled = false
        w.load(URLRequest(url: url))
        return w
    }
    func updateUIView(_ w: WKWebView, context: Context) {}
}
