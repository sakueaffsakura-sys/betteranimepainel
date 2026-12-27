import Foundation

enum AppConfig {
    static let supabase = "https://rexhwwqjmblsmwfyfnwo.supabase.co"
    static let supabaseKey = "sb_publishable_cSHuHcGW0-zy9Wl4rA-15A_Nq4pNTkG"
    static let api = "https://api.animefire.one"
    static let animeEdge = "https://rexhwwqjmblsmwfyfnwo.supabase.co/functions/v1/anime-api"
    static let site = "https://betteranime.org"
    /// Servidores de vídeo liberados para a API (mesma lista do Android).
    static let authorizedHosts: Set<String> = ["akumast.net"]
    static let idPattern = "[A-Za-z0-9_-]{1,80}"
}

/// Obra do catálogo (rota "/anime/<id>").
struct CatalogRef: Hashable, Identifiable, Codable {
    var title: String
    var path: String
    var image: String = ""
    var id: String { path }
    var animeId: String { String(path.dropFirst("/anime/".count)) }
    var isCustom: Bool { path.matches("/anime/ba_[a-z0-9]{9}") }
    static func valid(_ path: String) -> Bool { path.matches("/anime/\(AppConfig.idPattern)") }

    func json() -> JSON { ["title": title, "path": path, "image": image] }
    static func from(_ o: JSON) -> CatalogRef? {
        let path = o.str("path"), title = o.str("title")
        guard valid(path), !title.trimmed.isEmpty else { return nil }
        return CatalogRef(title: title, path: path, image: o.str("image"))
    }
}

struct Episode: Hashable, Identifiable {
    var number: Int
    var title: String
    var language: String = ""
    var season: Int = 1
    var episodeId: String?
    var image: String = ""
    var id: String { "\(season):\(number)" }
    var label: String { title.isEmpty ? String(format: "Episódio %02d", number) : title }
}

struct AnimeDetail {
    var ref: CatalogRef
    var year: String
    var genres: [String]
    var synopsis: String
    var poster: String
    var age: Int
    var season: Int
    var seasons: [Int]
    var episodes: [Episode]
    var movie: Bool
    var runtime: String
}

/// Entrada do histórico (mesmo formato JSON do Android: biblioteca da conta é a mesma nos dois apps).
struct WatchEntry: Identifiable, Hashable {
    var ref: CatalogRef
    var episode: Episode
    var language: String
    var time: Date
    var position: Double // segundos
    var duration: Double
    var hidden: Bool = false
    var id: String { ref.path }
    var progress: Double { duration > 0 ? min(1, position / duration) : 0 }

    func json() -> JSON {
        var o: JSON = ["ref": ref.json(), "season": episode.season, "episode": episode.number,
                       "episodeTitle": episode.title, "language": language,
                       "time": Int64(time.timeIntervalSince1970 * 1000), "position": Int64(position * 1000),
                       "duration": Int64(duration * 1000), "hidden": hidden]
        o["episodeId"] = episode.episodeId ?? NSNull()
        return o
    }
    static func from(_ x: JSON) -> WatchEntry? {
        guard let r = x.obj("ref").flatMap(CatalogRef.from), let n = x.int("episode") else { return nil }
        let id = x.str("episodeId")
        let ep = Episode(number: n, title: x.str("episodeTitle"), language: x.str("language"),
                         season: max(1, min(100, x.int("season") ?? 1)),
                         episodeId: id.matches(AppConfig.idPattern) ? id : nil)
        return WatchEntry(ref: r, episode: ep, language: x.str("language"),
                          time: Date(timeIntervalSince1970: Double(x.int("time") ?? 0) / 1000),
                          position: Double(x.int("position") ?? 0) / 1000, duration: Double(x.int("duration") ?? 0) / 1000,
                          hidden: x.bool("hidden"))
    }
}

struct Release: Identifiable, Hashable {
    var ref: CatalogRef
    var season: Int
    var episode: Int
    var language: String
    var episodeId: String
    var still: String
    var createdAt: Date?
    var id: String { episodeId + ref.path }
}

struct Hero: Identifiable, Hashable {
    var ref: CatalogRef
    var backdrop: String
    var alternative: String
    var id: String { ref.path }
}

struct SearchHit: Identifiable, Hashable {
    var ref: CatalogRef
    var audio: String = ""
    var year: String = ""
    var id: String { ref.path }
}

struct SchedulePick: Identifiable, Hashable {
    var ref: CatalogRef
    var time: String
    var newSeason: Bool
    var id: String { ref.path }
}

struct MediaSource: Identifiable, Hashable {
    var url: URL
    var hls: Bool
    var language: String
    var qualities: [String] = []
    var intro: ClosedRange<Double>? = nil
    var embed: Bool = false
    var note: String = ""
    var id: String { language + url.absoluteString }
}

struct UserProfile: Equatable {
    var id: String
    var name: String
    var email: String
    var validity: Date?
    var avatar: String
    var banner: String
    var isAdmin: Bool
    var isVip: Bool { (validity ?? .distantPast) > Date() }
}

struct ViewerProfile: Identifiable, Hashable, Codable {
    var id: String
    var name: String
    var avatar: String
    var setupDone: Bool = true
    var hasPin: Bool = false
}

struct Notice: Identifiable, Hashable {
    var id: Int
    var about: String
    var message: String
    var kind: String
    var createdAt: Date?
    var link: String
}

struct LiveRoom: Identifiable, Hashable {
    var id: String
    var title: String
    var animeTitle: String
    var image: String
    var episodeLabel: String
    var ownerName: String
    var ownerAvatar: String
    var ownerVerified: Bool
    var people: Int
}

struct Comment: Identifiable, Hashable {
    var id: Int
    var userId: String
    var author: String
    var avatar: String
    var body: String
    var createdAt: Date?
    var verified: Bool
    var parentId: Int?
    var spoiler: Bool
    var likes: Int
    var liked: Bool
}

struct VipPlan: Identifiable, Hashable {
    var id: String
    var name: String
    var months: Int
    var price: Double
    var oldPrice: Double?
    var badge: String
    var note: String
    var button: String
    var benefits: [(String, Bool)]
    static func == (a: VipPlan, b: VipPlan) -> Bool { a.id == b.id }
    func hash(into h: inout Hasher) { h.combine(id) }
}

struct VipOffer {
    var plans: [VipPlan]
    var trialDays: Int
    var buyLink: String
    var title: String
    var subtitle: String
    var terms: String
    var background: String
}

struct AppRemoteConfig {
    var maintenance = false
    var maintenanceMessage = ""
    var links: [String: String] = [:]
    var logo = ""
}

struct AvatarGroup: Identifiable, Hashable {
    var name: String
    var urls: [String]
    var id: String { name }
}

enum TMDB {
    private static let pattern = "https://image\\.tmdb\\.org/t/p/(?:original|w[0-9]{2,4})/([A-Za-z0-9_-]+\\.(?:jpg|jpeg|png|webp))"

    static func file(_ url: String) -> String? {
        let u = url.trimmed
        guard let r = u.range(of: "^" + pattern + "$", options: .regularExpression) else { return nil }
        return String(u[r]).components(separatedBy: "/").last
    }
    /// Mesma imagem em outro tamanho (w185, w342, w500, w780, original).
    static func sized(_ url: String, _ size: String) -> String {
        guard let name = file(url) else { return url }
        return "https://image.tmdb.org/t/p/\(size)/\(name)"
    }
    /// Pôster preferido do item da API (w500 > w342 > w185), nunca de outra obra.
    static func preferred(_ item: JSON) -> String {
        let original = item.str("poster_src").trimmed
        let srcset = item.str("poster_srcset").split(separator: ",").map {
            String(String($0).trimmed.split(separator: " ").first ?? "")
        }.filter { file($0) != nil }
        guard let name = file(original) ?? srcset.first.flatMap(file) else { return "" }
        let same = srcset.filter { file($0) == name }
        for size in ["/w500/", "/w342/", "/w185/"] { if let s = same.first(where: { $0.contains(size) }) { return s } }
        return "https://image.tmdb.org/t/p/w500/\(name)"
    }
    static func allowed(_ url: String) -> Bool {
        guard let u = URL(string: url), u.scheme == "https", let host = u.host else { return false }
        return (host == "image.tmdb.org" && u.path.hasPrefix("/t/p/")) ||
            (host == "rexhwwqjmblsmwfyfnwo.supabase.co" && u.path.hasPrefix("/storage/v1/object/public/"))
    }
}
