import Foundation

struct EpisodeInfo {
    var title: String
    var sources: [MediaSource]
    var next: Episode?
}

/// Descobre os vídeos de um episódio: players cadastrados no painel (vídeo, pCloud, embed) e os da API.
enum Playback {
    private static let api = AppConfig.api

    static func load(ref: CatalogRef, episode: Episode) async throws -> EpisodeInfo {
        guard await Catalog.Filter.shared.allows(ref) else { throw MetaHTTP.Failure(message: "Este título não está disponível no app.") }
        async let custom = customSources(ref: ref, episode: episode)
        var apiInfo = EpisodeInfo(title: episode.title, sources: [], next: nil)
        var apiError: Error?
        if !ref.isCustom, let id = episode.episodeId {
            do { apiInfo = try await apiEpisode(ref: ref, id: id, season: episode.season, number: episode.number) }
            catch { apiError = error }
        }
        let own = await custom
        // Players do painel entram no lugar do mesmo idioma da API (ou suprem a falta dele).
        var langs = Set<String>()
        let combined = (own + apiInfo.sources).filter { langs.insert($0.language.lowercased()).inserted }
        if combined.isEmpty {
            if let apiError { throw apiError }
            throw MetaHTTP.Failure(message: ref.isCustom ? "Este episódio ainda não tem vídeo." : "Nenhum player disponível para este episódio agora.")
        }
        var info = apiInfo
        info.sources = combined
        if info.title.isEmpty { info.title = episode.title }
        if let manual = await Cloud.shared.manualIntro(animeId: ref.animeId) {
            info.sources = info.sources.map { var s = $0; if s.intro == nil { s.intro = manual }; return s }
        }
        return info
    }

    private static func apiEpisode(ref: CatalogRef, id: String, season: Int, number: Int) async throws -> EpisodeInfo {
        let root = try await MetaHTTP.shared.object("\(api)/episode/\(id)?v=3")
        guard let item = root.obj("data"), let anime = item.obj("anime") else { throw MetaHTTP.Failure(message: "Formato do episódio inesperado") }
        guard item.str("id") == id, "/anime/" + anime.str("id") == ref.path, item.seasonOrOne() == season, item.int("number") == number
        else { throw MetaHTTP.Failure(message: "Episódio não confere com a obra") }
        let sources: [MediaSource] = item.arr("streams").prefix(30).compactMap { s in
            guard !s.bool("is_offline", true) else { return nil }
            let label: String
            switch s.str("audio").lowercased().trimmed {
            case "legendado": label = "Legendado"
            case "dublado": label = "Dublado"
            case "original": label = "Original"
            default: return nil
            }
            guard let url = URL(string: s.str("url")), url.scheme == "https", let host = url.host?.lowercased(),
                  AppConfig.authorizedHosts.contains(where: { host == $0 || host.hasSuffix("." + $0) }) else { return nil }
            let format = [s.str("mime_type"), s.str("content_type"), s.str("format")].first { !$0.isEmpty }?
                .split(separator: ";").first.map { String($0).trimmed.lowercased() } ?? ""
            let hls: Bool
            switch format {
            case "hls", "application/vnd.apple.mpegurl", "application/x-mpegurl", "audio/mpegurl": hls = true
            case "mp4", "video/mp4": hls = false
            case "": hls = !url.path.lowercased().hasSuffix(".mp4")
            default: return nil
            }
            let qualities = s.strings("qualities").filter { $0.matches("[1-9][0-9]{2,3}p(?:-x264)?") }
            return MediaSource(url: url, hls: hls, language: label, qualities: qualities, intro: IntroMarkers.find(s.arr("chapters")))
        }
        var next: Episode?
        if let ep = item.obj("nextEpisode") {
            let nid = ep.str("id"), ns = ep.seasonOrOne(), nn = ep.int("number") ?? 0
            if nid.matches(AppConfig.idPattern), (1...100).contains(ns), (1...10000).contains(nn) {
                next = Episode(number: nn, title: String((ep.isNull("title") ? "" : ep.str("title")).prefix(180)),
                               language: ep.str("audio"), season: ns, episodeId: nid,
                               image: TMDB.allowed(ep.str("still_src")) ? ep.str("still_src") : "")
            }
        }
        return EpisodeInfo(title: String((item.isNull("title") ? "" : item.str("title")).prefix(180)), sources: sources, next: next)
    }

    private static func customSources(ref: CatalogRef, episode: Episode) async -> [MediaSource] {
        let rows = await Cloud.shared.customMedia(animeId: ref.animeId, season: episode.season, number: episode.number)
        var out: [MediaSource] = []
        for m in rows {
            let language: String
            switch m.audio { case "dublado": language = "Dublado"; case "legendado": language = "Legendado"; default: continue }
            if m.kind == "embed" {
                if let u = URL(string: m.url) { out.append(MediaSource(url: u, hls: false, language: language, embed: true)) }
                continue
            }
            if m.kind == "pcloud" {
                if let s = await PCloud.source(shareURL: m.url, language: language) { out.append(s) }
                continue
            }
            guard let u = URL(string: m.url), u.scheme == "https" else { continue }
            out.append(MediaSource(url: u, hls: u.path.lowercased().hasSuffix(".m3u8"), language: language))
        }
        return out
    }
}

/// Vídeos guardados no pCloud (painel > Obras, tipo pCloud).
/// MP4: o endereço direto é pedido pelo próprio iPhone (o pCloud amarra o link ao IP de quem pediu).
/// M3U8 (pasta com pedaços): vem pelo servidor do site, que troca cada pedaço pelo endereço certo.
enum PCloud {
    private static let hosts = ["https://api.pcloud.com", "https://eapi.pcloud.com"]

    static func ref(_ link: String) -> (code: String, fileId: String?)? {
        guard let u = URLComponents(string: link), u.scheme == "https", let host = u.host?.lowercased(),
              host.hasSuffix("pcloud.link") || host.hasSuffix("pcloud.com"),
              let code = u.queryItems?.first(where: { $0.name == "code" })?.value, code.matches("[A-Za-z0-9_-]{6,80}") else { return nil }
        var fileId = u.queryItems?.first(where: { $0.name == "fileid" })?.value
        if let frag = u.fragment, let r = frag.range(of: "fileid=([0-9]+)", options: .regularExpression) {
            fileId = String(frag[r].dropFirst("fileid=".count))
        }
        return (code, fileId.flatMap { $0.matches("[0-9]{1,20}") ? $0 : nil })
    }

    static func source(shareURL: String, language: String) async -> MediaSource? {
        guard let (code, fileId) = ref(shareURL) else { return nil }
        if let direct = await direct(code: code, fileId: fileId), let u = URL(string: direct) {
            if !u.path.lowercased().hasSuffix(".m3u8") { return MediaSource(url: u, hls: false, language: language) }
        }
        var c = URLComponents(string: AppConfig.site + "/api/pcloud/hls")!
        c.queryItems = [URLQueryItem(name: "code", value: code)] + (fileId.map { [URLQueryItem(name: "fileid", value: $0)] } ?? [])
        guard let url = c.url else { return nil }
        // Confere se a pasta responde (e quantos pedaços já subiram) antes de oferecer o player.
        var req = URLRequest(url: url); req.httpMethod = "GET"; req.timeoutInterval = 12
        guard let (_, resp) = try? await URLSession.shared.data(for: req), let http = resp as? HTTPURLResponse, http.statusCode == 200 else { return nil }
        var note = ""
        if let seg = http.value(forHTTPHeaderField: "x-hls-segments"), let r = seg.range(of: "^[0-9]+/[0-9]+$", options: .regularExpression) {
            let parts = seg[r].split(separator: "/").compactMap { Int($0) }
            if parts.count == 2, parts[0] < parts[1] { note = "Ainda enviando: \(parts[0]) de \(parts[1]) partes disponíveis" }
        }
        return MediaSource(url: url, hls: true, language: language, note: note)
    }

    private static func direct(code: String, fileId: String?) async -> String? {
        for host in hosts {
            var c = URLComponents(string: host + "/getpublinkdownload")!
            c.queryItems = [URLQueryItem(name: "code", value: code)] + (fileId.map { [URLQueryItem(name: "fileid", value: $0)] } ?? [])
            guard let url = c.url else { continue }
            var req = URLRequest(url: url); req.timeoutInterval = 10
            req.setValue("application/json", forHTTPHeaderField: "Accept")
            guard let (data, _) = try? await URLSession.shared.data(for: req), let o = JSONTools.object(data) else { continue }
            let result = o.int("result") ?? -1
            if result == 0 {
                let h = (o["hosts"] as? [String])?.first ?? "", path = o.str("path")
                guard h.matches("[a-z0-9.-]+\\.pcloud\\.com"), path.hasPrefix("/") else { return nil }
                return "https://\(h)\(path)"
            }
            if result != 7001 && result != 7002 { return nil } // outra região (EUA x Europa): tenta a outra
        }
        return nil
    }
}

/// Abertura nos "chapters" do stream (título "Abertura/Opening/OP/Intro", início e fim em s, ms ou mm:ss).
enum IntroMarkers {
    private static func seconds(_ o: JSON, _ keys: [String]) -> Double? {
        for k in keys where !o.isNull(k) {
            var n: Double?
            if let v = o[k] as? NSNumber { n = v.doubleValue }
            else if let s = o[k] as? String {
                let t = s.trimmed
                if t.contains(":") {
                    var acc = 0.0, ok = true
                    for part in t.split(separator: ":") { if let d = Double(part) { acc = acc * 60 + d } else { ok = false } }
                    n = ok ? acc : nil
                } else { n = Double(t) }
            }
            if let n, n >= 0 { return n > 20_000 ? n / 1000 : n }
        }
        return nil
    }

    static func find(_ chapters: [JSON]) -> ClosedRange<Double>? {
        struct Ch { let name: String; let start: Double; let end: Double? }
        let list: [Ch] = chapters.prefix(50).compactMap { o in
            let name = ["title", "name", "type", "label", "kind"].map { o.str($0) }.first { !$0.isEmpty } ?? ""
            guard let start = seconds(o, ["start", "start_time", "startTime", "from", "begin", "time"]) else { return nil }
            return Ch(name: name, start: start, end: seconds(o, ["end", "end_time", "endTime", "to", "finish", "stop"]))
        }.sorted { $0.start < $1.start }
        guard let idx = list.firstIndex(where: { $0.name.range(of: "(?i)(abertura|opening|\\bop\\b|intro)", options: .regularExpression) != nil })
        else { return nil }
        let c = list[idx]
        guard let end = c.end ?? (idx + 1 < list.count ? list[idx + 1].start : nil), end > c.start,
              end - c.start <= 240, end - c.start >= 5 else { return nil }
        return c.start...end
    }
}
