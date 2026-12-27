import Foundation

struct HomeFeed {
    var heroes: [Hero] = []
    var popular: [CatalogRef] = []
    var releases: [Release] = []
    var rows: [(String, [CatalogRef])] = []
}

struct SearchPage {
    var items: [SearchHit]
    var nextPage: Int?
    var genres: [String]
}

/// Catálogo: a mesma API pública e as obras próprias do painel que o app Android usa.
enum Catalog {
    private static let api = AppConfig.api

    // MARK: Filtro (obras bloqueadas no painel)

    actor Filter {
        static let shared = Filter()
        private var paths = Set<String>()
        private var titles = Set<String>()
        private var loadedAt = Date.distantPast
        func refresh() async {
            guard Date().timeIntervalSince(loadedAt) > 600 else { return }
            if let (p, t) = await Cloud.shared.blockedAnimes() { paths = p; titles = t; loadedAt = Date() }
        }
        func allows(_ ref: CatalogRef) -> Bool { !paths.contains(ref.path) && !titles.contains(ref.title.folded) }
        func filter<T>(_ list: [T], _ ref: (T) -> CatalogRef) -> [T] { list.filter { allows(ref($0)) } }
    }

    private static func title(_ item: JSON) -> String {
        let t = item.obj("titles")
        for lang in ["BR", "US", "JP"] {
            if let v = t?.str(lang).trimmed, !(t?.isNull(lang) ?? true), !v.isEmpty, v.count <= 300 { return v }
        }
        return ""
    }
    private static func ref(_ item: JSON) -> CatalogRef? {
        let id = item.str("id")
        let name = title(item)
        guard id.matches(AppConfig.idPattern), !name.isEmpty else { return nil }
        let poster = TMDB.preferred(item)
        return CatalogRef(title: name, path: "/anime/" + id, image: TMDB.allowed(poster) ? poster : "")
    }

    // MARK: Início

    static func home() async throws -> HomeFeed {
        await Filter.shared.refresh()
        let root = try await MetaHTTP.shared.object("\(api)/home?v=3")
        guard let data = root.obj("data") else { throw MetaHTTP.Failure(message: "Formato da tela inicial inesperado") }
        var feed = HomeFeed()
        feed.heroes = (data.obj("hero")?.arr("items") ?? []).prefix(10).compactMap { item in
            guard var r = ref(item) else { return nil }
            let backdrop = item.str("backdrop_src")
            let image = TMDB.allowed(backdrop) ? TMDB.sized(backdrop, "w1280") : r.image
            guard !image.isEmpty else { return nil }
            if r.image.isEmpty { r.image = image }
            return Hero(ref: r, backdrop: image, alternative: item.obj("titles")?.str("JP") ?? "")
        }
        let carousels = data.arr("carousels")
        func items(_ key: String) -> [JSON] { carousels.first { $0.str("key") == key }?.arr("items") ?? [] }
        feed.popular = items("most-liked").prefix(60).compactMap { ref($0) }.filter { !$0.image.isEmpty }
        feed.releases = items("new-episodes").prefix(60).compactMap { item in
            let id = item.str("id"), season = item.seasonOrOne(), number = item.int("number") ?? 0
            guard id.matches(AppConfig.idPattern), (1...100).contains(season), (1...10000).contains(number) else { return nil }
            let animeId = item.obj("anime")?.str("id") ?? item.str("anime_id")
            let poster = TMDB.preferred(item)
            let still = item.str("still_src")
            // Lançamento pela API: o caminho da obra vem do próprio item (ou da Home); sem ele, abre pelo título na busca.
            let path = animeId.matches(AppConfig.idPattern) ? "/anime/" + animeId : ""
            return Release(ref: CatalogRef(title: title(item), path: path, image: TMDB.allowed(poster) ? poster : ""),
                           season: season, episode: number, language: item.str("audio"), episodeId: id,
                           still: TMDB.allowed(still) ? still : "", createdAt: ISODate.parse(item.str("created_at")))
        }
        // Relaciona lançamentos sem caminho às obras das outras fileiras pelo título.
        var byTitle: [String: CatalogRef] = [:]
        for c in carousels where c.str("key") != "new-episodes" {
            for item in c.arr("items") where item["number"] == nil { if let r = ref(item) { byTitle[r.title.folded] = byTitle[r.title.folded] ?? r } }
        }
        for h in feed.heroes { byTitle[h.ref.title.folded] = byTitle[h.ref.title.folded] ?? h.ref }
        feed.releases = feed.releases.compactMap { r in
            var r = r
            // Sem caminho conhecido: fica com o título e é resolvido pela busca ao tocar (Catalog.resolve).
            if r.ref.path.isEmpty, let known = byTitle[r.ref.title.folded] {
                r.ref.path = known.path
                if r.ref.image.isEmpty { r.ref.image = known.image }
            }
            return r.ref.title.isEmpty ? nil : r
        }
        feed.releases = await withManualReleases(feed.releases, known: byTitle)
        // Outras fileiras da API (com título próprio).
        for c in carousels where !["most-liked", "new-episodes"].contains(c.str("key")) {
            let name = c.str("title").trimmed
            let list = c.arr("items").prefix(40).compactMap { $0["number"] == nil ? ref($0) : nil }.filter { !$0.image.isEmpty }
            if !name.isEmpty, list.count >= 4 { feed.rows.append((name, list)) }
        }
        let f = Filter.shared
        feed.heroes = await f.filter(feed.heroes) { $0.ref }
        feed.popular = await f.filter(feed.popular) { $0 }
        feed.releases = await f.filter(feed.releases) { $0.ref }
        var rows: [(String, [CatalogRef])] = []
        for (n, l) in feed.rows { rows.append((n, await f.filter(l) { $0 })) }
        feed.rows = rows
        return feed
    }

    /// Episódios cadastrados no painel entram em "Lançamentos" (últimos 30 dias, até 4 por obra).
    private static func withManualReleases(_ api: [Release], known: [String: CatalogRef]) async -> [Release] {
        let manual = await Cloud.shared.recentReleases()
        guard !manual.isEmpty else { return api }
        let customs = Dictionary((await customWorks()).map { ($0.ref.animeId, $0) }, uniquingKeysWith: { a, _ in a })
        let apiIds = Set(api.map(\.episodeId))
        let since = Date().addingTimeInterval(-30 * 86400)
        var groups: [String: (Cloud.ManualRelease, Set<String>)] = [:]
        var order: [String] = []
        var perAnime: [String: Int] = [:]
        for m in manual {
            guard let at = ISODate.parse(m.createdAt), at >= since, (1...10000).contains(m.number), (1...100).contains(m.season) else { continue }
            let own = m.animeId.matches("ba_[a-z0-9]{9}")
            if own && customs[m.animeId] == nil { continue }
            guard let id = own ? "\(m.animeId)_\(m.season)_\(m.number)" : m.episodeId, !apiIds.contains(id) else { continue }
            if groups[id] != nil { groups[id]!.1.insert(m.audio); continue }
            let n = perAnime[m.animeId] ?? 0
            if n >= 4 { continue }
            perAnime[m.animeId] = n + 1
            groups[id] = (m, [m.audio]); order.append(id)
            if order.count >= 24 { break }
        }
        let extra: [Release] = order.compactMap { id in
            guard let (m, audios) = groups[id] else { return nil }
            let custom = customs[m.animeId]
            let title = custom?.ref.title ?? m.title
            guard !title.isEmpty else { return nil }
            let language = audios.contains("dublado") && audios.contains("legendado") ? "Dublado & Legendado" : audios.contains("dublado") ? "Dublado" : "Legendado"
            let image = custom?.ref.image ?? known[title.folded]?.image ?? ""
            return Release(ref: CatalogRef(title: title, path: "/anime/" + m.animeId, image: image), season: m.season, episode: m.number,
                           language: language, episodeId: id, still: "", createdAt: ISODate.parse(m.createdAt))
        }
        return Array((extra + api).sorted { ($0.createdAt ?? .distantPast) > ($1.createdAt ?? .distantPast) }.prefix(60))
    }

    // MARK: Obras próprias do painel

    struct CustomWork { let ref: CatalogRef; let alt: String; let movie: Bool; let audio: String; let year: String; let genres: [String] }
    private actor CustomCache { var value: (Date, [CustomWork])?; func set(_ v: [CustomWork]) { value = (Date(), v) } }
    private static let customCache = CustomCache()

    static func customWorks() async -> [CustomWork] {
        if let v = await customCache.value, Date().timeIntervalSince(v.0) < 300 { return v.1 }
        guard let rows = await Cloud.shared.customAnimes() else { return await customCache.value?.1 ?? [] }
        let list: [CustomWork] = rows.compactMap { o in
            let path = "/anime/" + o.str("id"), title = String(o.str("title").trimmed.prefix(200))
            guard path.matches("/anime/ba_[a-z0-9]{9}"), !title.isEmpty else { return nil }
            let year = o.int("year").map { (1900...2100).contains($0) ? String($0) : "" } ?? ""
            return CustomWork(ref: CatalogRef(title: title, path: path, image: o.str("poster_url").hasPrefix("https://") ? o.str("poster_url") : ""),
                              alt: o.str("title_alt").trimmed, movie: o.str("format") == "movie", audio: o.str("audio"), year: year,
                              genres: o.strings("genres").map(\.trimmed).filter { !$0.isEmpty })
        }
        await customCache.set(list)
        return list
    }

    private static func detailURL(_ ref: CatalogRef) -> String {
        ref.isCustom ? "\(AppConfig.animeEdge)?path=\(ref.path.urlQueryEncoded)" : "\(api)\(ref.path)?v=3"
    }

    // MARK: Obra

    static func detail(_ ref: CatalogRef, fresh: Bool = false) async throws -> AnimeDetail {
        guard CatalogRef.valid(ref.path) else { throw MetaHTTP.Failure(message: "Obra inválida") }
        guard await Filter.shared.allows(ref) else { throw MetaHTTP.Failure(message: "Este título não está disponível no app.") }
        let root = try await MetaHTTP.shared.object(detailURL(ref), fresh: fresh)
        guard let data = root.obj("data"), let hero = data.obj("hero") else { throw MetaHTTP.Failure(message: "Resposta sem dados da obra") }
        guard "/anime/" + hero.str("id") == ref.path else { throw MetaHTTP.Failure(message: "Identificação da obra divergente") }
        let rating = hero.str("age_rating").trimmed
        let age = rating.uppercased() == "L" ? 0 : (Int(rating) ?? 0)
        let rawEpisodes = data.arr("episodes").prefix(10000)
        let movie = hero.str("format").lowercased() == "movie"
        var seasons = Array(Set((data.arr("seasons").compactMap { $0.int("number") } + rawEpisodes.map { $0.seasonOrOne() }).filter { (1...100).contains($0) })).sorted()
        if seasons.isEmpty { seasons = [1] }
        var seen = Set<String>()
        let episodes: [Episode] = rawEpisodes.compactMap { ep in
            let n = ep.int("number") ?? 0, id = ep.str("id")
            guard (1...10000).contains(n), id.matches(AppConfig.idPattern) else { return nil }
            let s = ep.seasonOrOne()
            guard seen.insert("\(s):\(n)").inserted else { return nil }
            let still = ep.str("still_src")
            var title = ep.isNull("title") ? "" : ep.str("title")
            if title.isEmpty && movie && rawEpisodes.count == 1 { title = "Filme completo" }
            return Episode(number: n, title: title, language: ep.isNull("audio") ? "" : ep.str("audio"), season: s, episodeId: id,
                           image: TMDB.allowed(still) ? still : "")
        }.sorted { ($0.season, $0.number) < ($1.season, $1.number) }
        let poster = TMDB.preferred(hero)
        let backdrop = hero.str("backdrop_src")
        var r = ref
        r.image = TMDB.allowed(poster) ? poster : (ref.image.isEmpty && ref.isCustom ? hero.str("poster_src") : ref.image)
        let year = String(hero.str("published_at").prefix(4))
        return AnimeDetail(ref: r, year: year.matches("[0-9]{4}") ? year : "",
                           genres: hero.strings("genres"), synopsis: hero.isNull("synopsis") ? "" : hero.str("synopsis"),
                           poster: TMDB.allowed(backdrop) ? TMDB.sized(backdrop, "w1280") : r.image,
                           age: age, season: seasons.first ?? 1, seasons: seasons, episodes: episodes, movie: movie,
                           runtime: String((hero.isNull("runtime") ? "" : hero.str("runtime")).prefix(20)))
    }

    /// Obra pelo título exato (lançamentos que a API manda sem o caminho da obra).
    static func resolve(_ ref: CatalogRef) async -> CatalogRef? {
        if CatalogRef.valid(ref.path) { return ref }
        guard let page = try? await search(ref.title) else { return nil }
        let hit = page.items.first { $0.ref.title.folded == ref.title.folded } ?? page.items.first
        guard var r = hit?.ref else { return nil }
        if r.image.isEmpty { r.image = ref.image }
        return r
    }

    // MARK: Busca e listas

    private static func page(_ root: JSON, page: Int) -> SearchPage? {
        guard let data = root["data"] as? [Any], let meta = root.obj("meta") else { return nil }
        var seen = Set<String>()
        let items: [SearchHit] = data.compactMap { $0 as? JSON }.compactMap { item in
            guard let r = ref(item), seen.insert(r.path).inserted else { return nil }
            let audio = ["Dublado", "Legendado", "Dublado & Legendado"].contains(item.str("audio")) ? item.str("audio") : ""
            let year = String(item.str("published_at").prefix(4))
            return SearchHit(ref: r, audio: audio, year: year.matches("[0-9]{4}") ? year : "")
        }
        let last = meta.int("last_page") ?? page
        return SearchPage(items: items, nextPage: page < last ? page + 1 : nil, genres: meta.strings("genres").filter { !$0.isEmpty && $0.count <= 40 })
    }

    static func search(_ query: String, page n: Int = 1) async throws -> SearchPage {
        let q = query.trimmed
        guard !q.isEmpty else { return SearchPage(items: [], nextPage: nil, genres: []) }
        let root = try await MetaHTTP.shared.object("\(api)/animes/pesquisar?q=\(q.urlQueryEncoded)&v=3" + (n == 1 ? "" : "&page=\(n)"))
        var result = page(root, page: n) ?? SearchPage(items: [], nextPage: nil, genres: [])
        if n == 1 {
            let own = await customWorks().filter { $0.ref.title.folded.contains(q.folded) || (!$0.alt.isEmpty && $0.alt.folded.contains(q.folded)) }
                .map { SearchHit(ref: $0.ref, audio: $0.audio, year: $0.year) }
            result.items = own + result.items.filter { h in !own.contains { $0.ref.path == h.ref.path } }
        }
        await Filter.shared.refresh()
        result.items = await Filter.shared.filter(result.items) { $0.ref }
        return result
    }

    static func list(films: Bool, genre: String?, page n: Int) async throws -> SearchPage {
        let base = films ? "\(api)/animes/filmes" : "\(api)/animes"
        let g = genre.map { "genre=\($0.urlQueryEncoded)&" } ?? ""
        let root = try await MetaHTTP.shared.object("\(base)?\(g)page=\(n)")
        var result = page(root, page: n) ?? SearchPage(items: [], nextPage: nil, genres: [])
        if n == 1 {
            let own = await customWorks().filter { $0.movie == films && (genre == nil || $0.genres.contains { $0.caseInsensitiveCompare(genre!) == .orderedSame }) }
                .map { SearchHit(ref: $0.ref, audio: $0.audio, year: $0.year) }
            result.items = own + result.items.filter { h in !own.contains { $0.ref.path == h.ref.path } }
        }
        result.items = await Filter.shared.filter(result.items) { $0.ref }
        return result
    }

    // MARK: Calendário

    /// Programação da semana: índice 0 = domingo ... 6 = sábado.
    static func schedule() async throws -> [[SchedulePick]] {
        let root = try await MetaHTTP.shared.object("\(api)/animes/lancamentos?v=3")
        var days = Array(repeating: [SchedulePick](), count: 7)
        var seen = Set<String>()
        let parser = DateFormatter(); parser.locale = Locale(identifier: "en_US_POSIX"); parser.dateFormat = "yyyy-MM-dd"
        let cal = Calendar(identifier: .gregorian)
        for anime in (root.obj("data")?.arr("animes") ?? []).prefix(1000) {
            guard let r = ref(anime), let next = anime.obj("next_air"), let date = parser.date(from: next.str("date")) else { continue }
            let day = cal.component(.weekday, from: date) - 1
            guard seen.insert("\(day)\(r.path)").inserted else { continue }
            days[day].append(SchedulePick(ref: r, time: String(next.str("time").prefix(5)), newSeason: next.bool("is_new_season")))
        }
        for i in days.indices {
            days[i] = await Filter.shared.filter(days[i]) { $0.ref }.sorted { $0.time < $1.time }
        }
        return days
    }
}
