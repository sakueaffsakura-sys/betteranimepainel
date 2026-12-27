import Foundation
import Observation
import SwiftUI

/// Estado do app: conta, perfil escolhido e biblioteca (favoritos, histórico, episódios vistos).
/// A biblioteca é a mesma da conta no Android e no site (tabelas user_library / profile_library).
@MainActor @Observable
final class AppModel {
    enum Phase { case loading, signedOut, choosingProfile, ready, maintenance }

    var phase: Phase = .loading
    var user: UserProfile?
    var profiles: [ViewerProfile] = []
    var current: ViewerProfile?
    var config = AppRemoteConfig()
    var toast: String?

    var favorites: [CatalogRef] = []
    var completed: [CatalogRef] = []
    var history: [WatchEntry] = []
    var watched: [String: Set<Int>] = [:]

    private var pushTask: Task<Void, Never>?
    private var userId: String?
    private let defaults = UserDefaults.standard

    // MARK: Início

    func start() async {
        config = await Cloud.shared.config()
        guard await Cloud.shared.hasSession else { phase = .signedOut; return }
        await loadAccount()
    }

    private func loadAccount() async {
        do {
            let u = try await Cloud.shared.profile()
            user = u
            userId = u.id
            if config.maintenance && !u.isAdmin { phase = .maintenance; return }
            var list = (try? await Cloud.shared.viewerProfiles()) ?? []
            if list.isEmpty { list = [ViewerProfile(id: u.id, name: u.name.isEmpty ? "Perfil" : u.name, avatar: u.avatar)] }
            profiles = list
            let last = defaults.string(forKey: "last_profile_\(u.id)")
            if list.count == 1, !list[0].hasPin { await choose(list[0]) }
            else if let last, let p = list.first(where: { $0.id == last }), !p.hasPin, defaults.bool(forKey: "remember_profile") { await choose(p) }
            else { phase = .choosingProfile }
        } catch let e as CloudError where e.sessionInvalid {
            await signOut()
        } catch {
            // Sem internet: entra com o que está guardado no aparelho.
            if let id = await Cloud.shared.currentUserId() {
                userId = id
                let p = ViewerProfile(id: defaults.string(forKey: "last_profile_\(id)") ?? id, name: "Perfil", avatar: "")
                current = p
                loadLocal()
                phase = .ready
            } else { phase = .signedOut }
        }
    }

    func signIn(email: String, password: String) async throws {
        try await Cloud.shared.signIn(email: email, password: password)
        await loadAccount()
    }

    func signUp(name: String, email: String, password: String) async throws {
        try await Cloud.shared.signUp(name: name, email: email, password: password)
        await loadAccount()
    }

    func signOut() async {
        await Cloud.shared.clear()
        user = nil; userId = nil; current = nil; profiles = []
        favorites = []; completed = []; history = []; watched = [:]
        phase = .signedOut
    }

    func refreshUser() async {
        if let u = try? await Cloud.shared.profile() { user = u }
    }

    // MARK: Perfis

    var isMainProfile: Bool { current?.id == userId }

    func choose(_ profile: ViewerProfile, pin: String? = nil) async {
        current = profile
        defaults.set(profile.id, forKey: "last_profile_\(userId ?? "")")
        loadLocal()
        phase = .ready
        await syncLibrary()
    }

    func checkPin(_ profile: ViewerProfile, _ pin: String) async -> Bool {
        (try? await Cloud.shared.checkPin(profile: profile.id, pin: pin)) ?? false
    }

    func reloadProfiles() async {
        if let list = try? await Cloud.shared.viewerProfiles(), !list.isEmpty {
            profiles = list
            if let c = current, let fresh = list.first(where: { $0.id == c.id }) { current = fresh }
        }
    }

    func switchProfile() { phase = .choosingProfile }

    // MARK: Biblioteca

    private var owner: String { current?.id ?? userId ?? "local" }
    private var libraryProfile: String? { current?.id == userId ? nil : current?.id }

    private func export() -> JSON {
        var w: JSON = [:]
        for (k, v) in watched where !v.isEmpty { w[k] = v.sorted() }
        return ["favorites": favorites.map { $0.json() }, "completed": completed.map { $0.json() },
                "history": history.map { $0.json() }, "watched": w]
    }

    private func importLibrary(_ o: JSON) {
        func refs(_ key: String) -> [CatalogRef] {
            var seen = Set<String>()
            return o.arr(key).compactMap(CatalogRef.from).filter { seen.insert($0.path).inserted }
        }
        favorites = refs("favorites")
        completed = refs("completed")
        history = o.arr("history").prefix(100).compactMap(WatchEntry.from)
        var w: [String: Set<Int>] = [:]
        if let obj = o.obj("watched") {
            for (k, v) in obj { if let a = v as? [Any] { w[k] = Set(a.compactMap { ($0 as? NSNumber)?.intValue }) } }
        }
        watched = w
    }

    private func loadLocal() {
        if let d = defaults.data(forKey: "library_\(owner)"), let o = JSONTools.object(d) { importLibrary(o) }
        else { importLibrary([:]) }
    }

    private func changed() {
        defaults.set(JSONTools.data(export()), forKey: "library_\(owner)")
        defaults.set(Date().timeIntervalSince1970, forKey: "library_changed_\(owner)")
        pushTask?.cancel()
        let data = export(), profile = libraryProfile, key = owner
        pushTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            guard !Task.isCancelled else { return }
            if let at = try? await Cloud.shared.saveLibrary(data, profile: profile) {
                self?.defaults.set(at.timeIntervalSince1970, forKey: "library_synced_\(key)")
            }
        }
    }

    /// Deixa a biblioteca igual à da conta. Se este aparelho mudou depois da última gravação, manda a daqui.
    func syncLibrary() async {
        guard phase == .ready else { return }
        let key = owner, profile = libraryProfile
        guard let server = try? await Cloud.shared.loadLibrary(profile: profile) else {
            // Conta sem biblioteca ainda: recebe a deste aparelho.
            if !favorites.isEmpty || !history.isEmpty { _ = try? await Cloud.shared.saveLibrary(export(), profile: profile) }
            return
        }
        let localChanged = defaults.double(forKey: "library_changed_\(key)")
        let synced = defaults.double(forKey: "library_synced_\(key)")
        if localChanged > max(synced, server.1.timeIntervalSince1970) {
            if let at = try? await Cloud.shared.saveLibrary(export(), profile: profile) { defaults.set(at.timeIntervalSince1970, forKey: "library_synced_\(key)") }
        } else {
            importLibrary(server.0)
            defaults.set(JSONTools.data(server.0), forKey: "library_\(key)")
            defaults.set(server.1.timeIntervalSince1970, forKey: "library_synced_\(key)")
        }
    }

    func isFavorite(_ ref: CatalogRef) -> Bool { favorites.contains { $0.path == ref.path } }
    func toggleFavorite(_ ref: CatalogRef) {
        if let i = favorites.firstIndex(where: { $0.path == ref.path }) { favorites.remove(at: i); show("Removido da sua lista") }
        else { favorites.insert(ref, at: 0); show("Adicionado à sua lista") }
        changed()
    }

    func isCompleted(_ ref: CatalogRef) -> Bool { completed.contains { $0.path == ref.path } }
    func toggleCompleted(_ ref: CatalogRef) {
        if let i = completed.firstIndex(where: { $0.path == ref.path }) { completed.remove(at: i) } else { completed.insert(ref, at: 0) }
        changed()
    }

    private func watchedKey(_ ref: CatalogRef, _ season: Int) -> String { season == 1 ? ref.path : "\(ref.path):season:\(season)" }
    func isWatched(_ ref: CatalogRef, _ ep: Episode) -> Bool { watched[watchedKey(ref, ep.season)]?.contains(ep.number) ?? false }
    func toggleWatched(_ ref: CatalogRef, _ ep: Episode) {
        let k = watchedKey(ref, ep.season)
        var set = watched[k] ?? []
        if set.contains(ep.number) { set.remove(ep.number) } else { set.insert(ep.number) }
        watched[k] = set
        changed()
    }

    var continueWatching: [WatchEntry] { history.filter { !$0.hidden }.sorted { $0.time > $1.time } }

    func entry(for ref: CatalogRef) -> WatchEntry? { history.first { $0.ref.path == ref.path } }

    /// Guarda onde parou (chamado pelo player a cada poucos segundos e ao sair).
    func record(ref: CatalogRef, episode: Episode, language: String, position: Double, duration: Double) {
        guard CatalogRef.valid(ref.path), position.isFinite, duration.isFinite else { return }
        var r = ref
        if r.image.isEmpty, let old = entry(for: ref) { r.image = old.ref.image }
        history.removeAll { $0.ref.path == ref.path }
        history.insert(WatchEntry(ref: r, episode: episode, language: language, time: Date(), position: max(0, position), duration: max(0, duration)), at: 0)
        if history.count > 100 { history = Array(history.prefix(100)) }
        // Passou de 90%: marca o episódio como visto.
        if duration > 60, position / duration > 0.9 {
            let k = watchedKey(ref, episode.season)
            var set = watched[k] ?? []
            set.insert(episode.number)
            watched[k] = set
        }
        changed()
    }

    func hideFromContinue(_ entry: WatchEntry) {
        if let i = history.firstIndex(where: { $0.id == entry.id }) { history[i].hidden = true; changed() }
    }
    func removeHistory(_ entry: WatchEntry) { history.removeAll { $0.id == entry.id }; changed() }
    func clearHistory() { history = []; changed() }

    func show(_ message: String) {
        toast = message
        Task { try? await Task.sleep(nanoseconds: 2_200_000_000); if toast == message { toast = nil } }
    }
}
