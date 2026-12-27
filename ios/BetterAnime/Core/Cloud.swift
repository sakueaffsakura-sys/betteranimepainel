import Foundation
import Security

struct CloudError: LocalizedError {
    let message: String
    var status: Int = 0
    var sessionInvalid: Bool = false
    var errorDescription: String? { message }
}

/// Sessão guardada no Keychain do iPhone (não sai do aparelho).
enum Keychain {
    private static let service = "com.betteranime.session"
    static func set(_ value: String?, for key: String) {
        let base: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                   kSecAttrService as String: service, kSecAttrAccount as String: key]
        SecItemDelete(base as CFDictionary)
        guard let value else { return }
        var add = base
        add[kSecValueData as String] = Data(value.utf8)
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        SecItemAdd(add as CFDictionary, nil)
    }
    static func get(_ key: String) -> String? {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: key, kSecReturnData as String: true,
                                kSecMatchLimit as String: kSecMatchLimitOne]
        var out: AnyObject?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let d = out as? Data else { return nil }
        return String(data: d, encoding: .utf8)
    }
}

/// Ligação com o Supabase do BetterAnime (o mesmo do app Android e do painel).
actor Cloud {
    static let shared = Cloud()

    private var access: String?
    private var refresh: String?
    private var expiresAt = Date.distantPast
    private(set) var userId: String?
    private var refreshing: Task<Void, Error>?
    private let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 15
        c.timeoutIntervalForResource = 30
        return URLSession(configuration: c)
    }()

    init() {
        access = Keychain.get("access")
        refresh = Keychain.get("refresh")
        userId = Keychain.get("uid")
        if let e = Keychain.get("exp"), let t = Double(e) { expiresAt = Date(timeIntervalSince1970: t) }
    }

    var hasSession: Bool { refresh != nil }
    func currentUserId() -> String? { userId }

    private func save(_ o: JSON) throws {
        guard let a = o["access_token"] as? String, let r = o["refresh_token"] as? String,
              let uid = o.obj("user")?.str("id"), !uid.isEmpty else { throw CloudError(message: "Resposta de login inválida.") }
        access = a; refresh = r; userId = uid
        expiresAt = Date().addingTimeInterval(Double(o.int("expires_in") ?? 3600) - 60)
        Keychain.set(a, for: "access"); Keychain.set(r, for: "refresh"); Keychain.set(uid, for: "uid")
        Keychain.set(String(expiresAt.timeIntervalSince1970), for: "exp")
    }

    func clear() {
        access = nil; refresh = nil; userId = nil; expiresAt = .distantPast
        for k in ["access", "refresh", "uid", "exp"] { Keychain.set(nil, for: k) }
    }

    // MARK: HTTP

    @discardableResult
    private func http(_ method: String, _ path: String, body: Any? = nil, auth: Bool = true, prefer: String? = nil) async throws -> Data {
        guard let url = URL(string: AppConfig.supabase + path) else { throw CloudError(message: "Endereço inválido") }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue(AppConfig.supabaseKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + (auth ? (access ?? AppConfig.supabaseKey) : AppConfig.supabaseKey), forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if let prefer { if !prefer.isEmpty { req.setValue(prefer, forHTTPHeaderField: "Prefer") } }
        else if method == "POST" && path.hasPrefix("/rest/") { req.setValue("return=minimal", forHTTPHeaderField: "Prefer") }
        if let body { req.httpBody = (body as? Data) ?? JSONTools.data(body) }
        let data: Data, response: URLResponse
        do { (data, response) = try await session.data(for: req) }
        catch { throw CloudError(message: (error as? URLError)?.code == .notConnectedToInternet ? "Sem internet." : "Falha de conexão.") }
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else {
            let o = JSONTools.object(data) ?? [:]
            let raw = [o.str("msg"), o.str("error_description"), o.str("message"), o.str("error")].first { !$0.isEmpty } ?? "Erro \(code)"
            throw CloudError(message: Self.translate(raw), status: code)
        }
        return data
    }

    private static func translate(_ m: String) -> String {
        let l = m.lowercased()
        if l.contains("invalid login") { return "Email ou senha incorretos." }
        if l.contains("already registered") { return "Este email já está cadastrado." }
        if l.contains("email not confirmed") { return "Não foi possível entrar agora. Tente de novo em instantes." }
        if l.contains("password should") { return "A senha deve ter pelo menos 6 caracteres." }
        if l.contains("valid email") || l.contains("invalid format") { return "Email inválido." }
        return m
    }

    /// Renova o token (uma renovação por vez: duas em paralelo derrubariam a sessão).
    func ensureToken() async throws {
        if access != nil && Date() < expiresAt { return }
        if let running = refreshing { return try await running.value }
        guard let r = refresh else { throw CloudError(message: "Sessão expirada.", status: 401, sessionInvalid: true) }
        let task = Task<Void, Error> {
            do {
                let d = try await self.http("POST", "/auth/v1/token?grant_type=refresh_token", body: ["refresh_token": r], auth: false)
                try self.save(JSONTools.object(d) ?? [:])
            } catch let e as CloudError where (400...401).contains(e.status) {
                throw CloudError(message: "Sessão expirada. Entre novamente.", status: 401, sessionInvalid: true)
            }
        }
        refreshing = task
        defer { refreshing = nil }
        try await task.value
    }

    private func rpc(_ name: String, _ body: JSON = [:], auth: Bool = true) async throws -> Data {
        if auth { try await ensureToken() }
        return try await http("POST", "/rest/v1/rpc/\(name)", body: body, auth: auth, prefer: "")
    }
    private func rpcText(_ name: String, _ body: JSON = [:]) async throws -> String {
        let d = try await rpc(name, body)
        if let s = JSONTools.parse(d) as? String { return s }
        return String(data: d, encoding: .utf8)?.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "\"")) ?? ""
    }

    // MARK: Conta

    func signIn(email: String, password: String) async throws {
        let d = try await http("POST", "/auth/v1/token?grant_type=password", body: ["email": email.trimmed, "password": password], auth: false)
        try save(JSONTools.object(d) ?? [:])
    }

    func signUp(name: String, email: String, password: String) async throws {
        let d = try await http("POST", "/auth/v1/signup", body: ["email": email.trimmed, "password": password, "data": ["name": name.trimmed]], auth: false)
        if let o = JSONTools.object(d), o["access_token"] != nil { try save(o) }
        else { try await signIn(email: email, password: password) }
    }

    func profile() async throws -> UserProfile {
        try await ensureToken()
        guard let uid = userId else { throw CloudError(message: "Sem sessão", sessionInvalid: true) }
        let rows = JSONTools.array(try await http("GET", "/rest/v1/profiles?select=id,name,email,validity,avatar_url,banner_url,is_admin&id=eq.\(uid)"))
        guard let o = rows.first else { throw CloudError(message: "Conta não encontrada.", status: 401, sessionInvalid: true) }
        let https = { (s: String) in s.hasPrefix("https://") ? s : "" }
        return UserProfile(id: o.str("id"), name: o.str("name"), email: o.str("email"),
                           validity: o.isNull("validity") ? nil : ISODate.parse(o.str("validity")),
                           avatar: https(o.str("avatar_url")), banner: https(o.str("banner_url")), isAdmin: o.bool("is_admin"))
    }

    func updateName(_ name: String) async throws {
        try await ensureToken()
        try await http("PATCH", "/rest/v1/profiles?id=eq.\(userId ?? "")", body: ["name": name])
    }

    func nameAvailable(_ name: String) async -> String {
        guard let d = try? await rpc("name_available", ["p_name": name]) else { return "" }
        return (JSONTools.parse(d) as? String) ?? ""
    }

    func changePassword(email: String, current: String, new: String) async throws {
        do { try await signIn(email: email, password: current) }
        catch let e as CloudError { throw CloudError(message: e.status == 400 ? "Senha atual incorreta." : e.message, status: e.status) }
        try await http("PUT", "/auth/v1/user", body: ["password": new])
    }

    /// Aprova o login de uma TV pelo código que aparece nela.
    func approveTvLogin(_ code: String) async throws -> String {
        try await rpcText("tv_login_approve", ["p_code": code.trimmed.uppercased()])
    }

    func config() async -> AppRemoteConfig {
        guard let d = try? await http("GET", "/rest/v1/app_config?select=*&id=eq.1", auth: false),
              let o = JSONTools.array(d).first else { return AppRemoteConfig() }
        var links: [String: String] = [:]
        for k in ["discord", "facebook", "instagram", "twitter", "site"] {
            let v = o.str("link_\(k)").trimmed
            if v.hasPrefix("https://") { links[k] = v }
        }
        return AppRemoteConfig(maintenance: o.bool("maintenance"), maintenanceMessage: o.str("maintenance_message"),
                               links: links, logo: o.str("logo_url").hasPrefix("https://") ? o.str("logo_url") : "")
    }

    // MARK: Perfis

    private static let viewerCols = "id,name,avatar_url,setup_done,has_pin"
    private func viewer(_ o: JSON) -> ViewerProfile {
        ViewerProfile(id: o.str("id"), name: String(o.str("name").prefix(30)), avatar: o.str("avatar_url"),
                      setupDone: o.bool("setup_done", true), hasPin: o.bool("has_pin"))
    }

    func viewerProfiles() async throws -> [ViewerProfile] {
        try await ensureToken()
        let rows = JSONTools.array(try await http("GET", "/rest/v1/viewer_profiles?select=\(Self.viewerCols)&user_id=eq.\(userId ?? "")&order=position.asc,created_at.asc"))
        return rows.map(viewer)
    }

    func createViewerProfile(name: String, avatar: String) async throws -> ViewerProfile {
        try await ensureToken()
        let d = try await http("POST", "/rest/v1/viewer_profiles?select=\(Self.viewerCols)",
                               body: ["user_id": userId ?? "", "name": name, "avatar_url": avatar], prefer: "return=representation")
        guard let o = JSONTools.array(d).first else { throw CloudError(message: "Não foi possível criar o perfil.") }
        return viewer(o)
    }

    func updateViewerProfile(id: String, name: String, avatar: String) async throws {
        try await ensureToken()
        try await http("PATCH", "/rest/v1/viewer_profiles?id=eq.\(id)", body: ["name": name, "avatar_url": avatar, "setup_done": true])
        if id == userId { _ = try? await http("PATCH", "/rest/v1/profiles?id=eq.\(id)", body: ["avatar_url": avatar]) }
    }

    func deleteViewerProfile(id: String) async throws {
        try await ensureToken()
        try await http("DELETE", "/rest/v1/viewer_profiles?id=eq.\(id)")
    }

    func checkPin(profile: String, pin: String) async throws -> Bool {
        let d = try await rpc("check_profile_pin", ["p_profile": profile, "p_pin": pin])
        return (JSONTools.parse(d) as? Bool) ?? (String(data: d, encoding: .utf8)?.trimmed == "true")
    }

    func setPin(profile: String, pin: String, current: String?) async throws -> Bool {
        try await rpcText("set_profile_pin", ["p_profile": profile, "p_pin": pin, "p_current": current ?? NSNull()]) == "ok"
    }

    func avatarGallery() async -> [AvatarGroup] {
        guard let d = try? await http("GET", "/rest/v1/avatar_groups?select=name,position,id,avatar_images(url,position,id)&order=position.asc,id.asc", auth: false)
        else { return [] }
        return JSONTools.array(d).compactMap { g in
            let urls = g.arr("avatar_images").sorted { ($0.int("position") ?? 0, $0.int("id") ?? 0) < ($1.int("position") ?? 0, $1.int("id") ?? 0) }
                .map { $0.str("url") }.filter { $0.hasPrefix("https://") }
            return urls.isEmpty ? nil : AvatarGroup(name: String(g.str("name").prefix(40)), urls: urls)
        }
    }

    func bannerGallery() async -> [String] {
        guard let d = try? await http("GET", "/rest/v1/profile_banners?select=url&active=eq.true&order=position.asc,id.asc", auth: false) else { return [] }
        var seen = Set<String>()
        return JSONTools.array(d).map { $0.str("url") }.filter { $0.hasPrefix("https://") && seen.insert($0).inserted }
    }

    func setBanner(_ url: String) async throws {
        try await ensureToken()
        try await http("PATCH", "/rest/v1/profiles?id=eq.\(userId ?? "")", body: ["banner_url": url])
    }

    // MARK: Biblioteca (favoritos, histórico...) — mesma tabela e formato do Android

    func loadLibrary(profile: String?) async throws -> (JSON, Date)? {
        try await ensureToken()
        let extra = profile != nil && profile != userId
        let path = extra ? "/rest/v1/profile_library?select=data,updated_at&profile_id=eq.\(profile!)"
            : "/rest/v1/user_library?select=data,updated_at&user_id=eq.\(userId ?? "")"
        guard let row = JSONTools.array(try await http("GET", path)).first else { return nil }
        return (row.obj("data") ?? [:], ISODate.parse(row.str("updated_at")) ?? .distantPast)
    }

    func saveLibrary(_ data: JSON, profile: String?) async throws -> Date {
        try await ensureToken()
        let now = Date()
        let extra = profile != nil && profile != userId
        var row: JSON = ["user_id": userId ?? "", "data": data, "updated_at": ISODate.string(now)]
        if extra { row["profile_id"] = profile! }
        try await http("POST", extra ? "/rest/v1/profile_library?on_conflict=profile_id" : "/rest/v1/user_library?on_conflict=user_id",
                       body: row, prefer: "resolution=merge-duplicates,return=minimal")
        return now
    }

    // MARK: Catálogo do painel

    struct CustomMedia { let audio: String; let kind: String; let url: String }
    func customMedia(animeId: String, season: Int, number: Int) async -> [CustomMedia] {
        guard animeId.matches(AppConfig.idPattern),
              let d = try? await http("GET", "/rest/v1/episode_media?select=audio,kind,url&anime_id=eq.\(animeId)&season=eq.\(season)&number=eq.\(number)", auth: false)
        else { return [] }
        return JSONTools.array(d).prefix(10).compactMap { o in
            let url = o.str("url"), kind = o.str("kind").isEmpty ? "video" : o.str("kind")
            guard url.hasPrefix("https://"), url.count <= 1000, kind != "partner" else { return nil }
            return CustomMedia(audio: o.str("audio").lowercased(), kind: kind, url: url)
        }
    }

    struct ManualRelease { let animeId: String; let title: String; let season: Int; let number: Int; let audio: String; let episodeId: String?; let createdAt: String }
    func recentReleases() async -> [ManualRelease] {
        guard let d = try? await http("GET", "/rest/v1/episode_media?select=anime_id,anime_title,season,number,audio,episode_id,kind,created_at&order=created_at.desc&limit=200", auth: false)
        else { return [] }
        return JSONTools.array(d).compactMap { o in
            let id = o.str("anime_id")
            guard o.str("kind") != "partner", id.matches(AppConfig.idPattern) else { return nil }
            let ep = o.str("episode_id")
            return ManualRelease(animeId: id, title: String(o.str("anime_title").prefix(200)), season: o.int("season") ?? 1,
                                 number: o.int("number") ?? 0, audio: o.str("audio").lowercased(),
                                 episodeId: ep.matches(AppConfig.idPattern) ? ep : nil, createdAt: o.str("created_at"))
        }
    }

    func blockedAnimes() async -> (Set<String>, Set<String>)? {
        guard let d = try? await http("GET", "/rest/v1/blocked_animes?select=anime_id,title,titles&limit=5000", auth: false) else { return nil }
        var ids = Set<String>(), titles = Set<String>()
        for o in JSONTools.array(d) {
            let id = o.str("anime_id")
            guard id.matches(AppConfig.idPattern) else { continue }
            ids.insert("/anime/" + id)
            for t in [o.str("title")] + o.strings("titles").prefix(6) where !t.trimmed.isEmpty { titles.insert(t.folded) }
        }
        return (ids, titles)
    }

    func customAnimes() async -> [JSON]? {
        guard let d = try? await http("GET", "/rest/v1/custom_animes?select=id,title,title_alt,format,audio,year,genres,poster_url&visible=eq.true&order=created_at.desc&limit=300", auth: false)
        else { return nil }
        return JSONTools.array(d)
    }

    func manualIntro(animeId: String) async -> ClosedRange<Double>? {
        guard let d = try? await http("GET", "/rest/v1/anime_intros?select=start_sec,end_sec&anime_path=eq.\(("/anime/" + animeId).urlQueryEncoded)", auth: false),
              let o = JSONTools.array(d).first, let s = o.double("start_sec"), let e = o.double("end_sec"), e > s else { return nil }
        return s...e
    }

    // MARK: Avisos, salas, comentários

    func notices(limit: Int = 40) async throws -> [Notice] {
        try await ensureToken()
        let uid = userId ?? ""
        let d = try await http("GET", "/rest/v1/notifications?select=id,about,message,kind,user_id,created_at,link&or=(user_id.is.null,user_id.eq.\(uid))&order=id.desc&limit=\(limit)")
        return JSONTools.array(d).filter { $0.isNull("user_id") || $0.str("user_id") == uid }.map {
            Notice(id: $0.int("id") ?? 0, about: $0.str("about"), message: $0.str("message"), kind: $0.str("kind"),
                   createdAt: ISODate.parse($0.str("created_at")), link: $0.str("link"))
        }
    }

    func liveRooms() async -> [LiveRoom]? {
        guard let d = try? await rpc("list_rooms", ["p_mine": false]) else { return nil }
        return JSONTools.array(d).compactMap { o -> LiveRoom? in
            let id = o.str("id")
            guard id.matches("[0-9a-fA-F-]{36}") else { return nil }
            let here = o.bool("owner_here")
            let people = max(o.int("people") ?? 0, here ? 1 : 0)
            guard here || people > 0 else { return nil }
            func s(_ k: String) -> String { o.str(k) == "null" ? "" : o.str(k) }
            return LiveRoom(id: id, title: s("title").isEmpty ? "Assistindo " + s("anime_title") : s("title"),
                            animeTitle: s("anime_title"), image: s("backdrop").isEmpty ? s("poster") : s("backdrop"),
                            episodeLabel: s("episode_label"), ownerName: s("owner_name").isEmpty ? "Alguém" : s("owner_name"),
                            ownerAvatar: s("owner_avatar"), ownerVerified: o.bool("owner_verified"), people: people)
        }.sorted { $0.people > $1.people }
    }

    func comments(key: String) async throws -> [Comment] {
        try await ensureToken()
        let d = try await http("GET", "/rest/v1/episode_comments?select=id,user_id,author_name,author_avatar,author_verified,body,created_at,parent_id,spoiler,like_count&episode_key=eq.\(key.urlQueryEncoded)&order=created_at.desc&limit=80")
        let rows = JSONTools.array(d)
        var mine = Set<Int>()
        if !rows.isEmpty {
            let ids = rows.compactMap { $0.int("id") }.map(String.init).joined(separator: ",")
            if let l = try? await http("GET", "/rest/v1/comment_likes?select=comment_id&user_id=eq.\(userId ?? "")&comment_id=in.(\(ids))") {
                mine = Set(JSONTools.array(l).compactMap { $0.int("comment_id") })
            }
        }
        return rows.map { o in
            let id = o.int("id") ?? 0
            return Comment(id: id, userId: o.str("user_id"), author: o.str("author_name").isEmpty ? "Usuário" : o.str("author_name"),
                           avatar: o.str("author_avatar"), body: o.str("body"), createdAt: ISODate.parse(o.str("created_at")),
                           verified: o.bool("author_verified"), parentId: o.isNull("parent_id") ? nil : o.int("parent_id"),
                           spoiler: o.bool("spoiler"), likes: o.int("like_count") ?? 0, liked: mine.contains(id))
        }
    }

    func postComment(key: String, body: String, parent: Int?, spoiler: Bool) async throws {
        try await ensureToken()
        var o: JSON = ["episode_key": key, "body": body.trimmed, "spoiler": spoiler]
        if let parent { o["parent_id"] = parent }
        try await http("POST", "/rest/v1/episode_comments", body: o)
    }

    func toggleLike(_ id: Int) async throws -> (Bool, Int) {
        let o = JSONTools.object(try await rpc("toggle_comment_like", ["p_id": id])) ?? [:]
        return (o.bool("liked"), o.int("count") ?? 0)
    }

    func deleteComment(_ id: Int) async throws {
        try await ensureToken()
        try await http("DELETE", "/rest/v1/episode_comments?id=eq.\(id)")
    }

    func reportEpisode(key: String, path: String, title: String, label: String, reason: String, details: String) async throws {
        try await ensureToken()
        try await http("POST", "/rest/v1/episode_reports", body: ["episode_key": key, "anime_path": String(path.prefix(120)),
            "anime_title": String(title.prefix(160)), "episode_label": String(label.prefix(160)), "reason": reason,
            "details": String(details.trimmed.prefix(500)), "app_version": 1])
    }

    func sendSuggestion(kind: String, body: String) async throws {
        try await ensureToken()
        try await http("POST", "/rest/v1/suggestions", body: ["user_id": userId ?? "", "kind": kind, "body": String(body.trimmed.prefix(600))])
    }

    // MARK: VIP

    func vipOffer() async throws -> VipOffer {
        let d = try await http("GET", "/rest/v1/app_config?select=vip_price_month,vip_price_year,vip_buy_link,vip_trial_days,vip_plans,vip_bg_url,vip_title,vip_subtitle,pay_mode,vip_accent,vip_terms&id=eq.1", auth: false)
        guard let o = JSONTools.array(d).first else { throw CloudError(message: "Planos indisponíveis.") }
        let plans: [VipPlan] = o.arr("vip_plans").compactMap { p in
            guard p.bool("active", true), !p.str("id").isEmpty, let price = p.double("price"), price > 0 else { return nil }
            let benefits = p.arr("benefits").map { ($0.str("t"), $0.bool("ok", true)) }.filter { !$0.0.isEmpty }
            return VipPlan(id: p.str("id"), name: p.str("name").isEmpty ? "VIP" : p.str("name"), months: p.int("months") ?? 1,
                           price: price, oldPrice: (p.double("old_price") ?? 0) > 0 ? p.double("old_price") : nil,
                           badge: p.str("badge"), note: p.str("note"), button: p.str("button").isEmpty ? "Assinar agora" : p.str("button"),
                           benefits: benefits)
        }
        return VipOffer(plans: plans, trialDays: o.int("vip_trial_days") ?? 0, buyLink: o.str("vip_buy_link").hasPrefix("https://") ? o.str("vip_buy_link") : "",
                        title: o.str("vip_title"), subtitle: o.str("vip_subtitle"), terms: o.str("vip_terms"),
                        background: o.str("vip_bg_url").hasPrefix("https://") ? o.str("vip_bg_url") : "")
    }

    func vipCheckout(plan: String) async throws -> URL {
        try await ensureToken()
        let o = JSONTools.object(try await http("POST", "/functions/v1/mp-checkout", body: ["plan_id": plan])) ?? [:]
        guard o.str("url").hasPrefix("https://"), let u = URL(string: o.str("url")) else {
            throw CloudError(message: o.str("error").isEmpty ? "Não foi possível abrir o pagamento." : o.str("error"))
        }
        return u
    }

    func redeemVip(_ code: String) async throws -> String { try await rpcText("redeem_vip_code", ["p_code": code.trimmed]) }
    func startTrial() async throws -> String { try await rpcText("start_vip_trial") }
    func useReferral(_ code: String) async throws -> String { try await rpcText("use_referral_code", ["p_code": code.trimmed]) }
    func myReferral() async -> String? {
        guard let s = try? await rpcText("my_referral"), !s.isEmpty, s != "null" else { return nil }
        return s
    }
}
