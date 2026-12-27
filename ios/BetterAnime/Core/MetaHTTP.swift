import Foundation

/// Metadados públicos (API do catálogo e a função das obras próprias). Só HTTPS, sem credenciais,
/// cache curto em memória e pedidos iguais simultâneos compartilhados.
actor MetaHTTP {
    static let shared = MetaHTTP()

    struct Failure: LocalizedError {
        let message: String
        var errorDescription: String? { message }
    }

    private let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 9
        c.timeoutIntervalForResource = 20
        c.requestCachePolicy = .reloadIgnoringLocalCacheData
        c.httpMaximumConnectionsPerHost = 4
        return URLSession(configuration: c)
    }()
    private var cache: [String: (Date, Data)] = [:]
    private var inflight: [String: Task<Data, Error>] = [:]
    private var limitedUntil = Date.distantPast
    private let ttl: TimeInterval = 90

    func invalidate(_ url: String) { cache[url] = nil }

    func get(_ endpoint: String, fresh: Bool = false) async throws -> Any {
        let data = try await raw(endpoint, fresh: fresh)
        guard let value = JSONTools.parse(data) else { throw Failure(message: "Resposta inválida") }
        return value
    }

    func object(_ endpoint: String, fresh: Bool = false) async throws -> JSON {
        guard let o = try await get(endpoint, fresh: fresh) as? JSON else { throw Failure(message: "Formato inesperado") }
        return o
    }

    private func raw(_ endpoint: String, fresh: Bool) async throws -> Data {
        if !fresh, let hit = cache[endpoint], Date().timeIntervalSince(hit.0) < ttl { return hit.1 }
        if Date() < limitedUntil { throw Failure(message: "Muitos pedidos agora. Tente de novo em instantes.") }
        if let running = inflight[endpoint] { return try await running.value }
        guard let url = URL(string: endpoint), url.scheme == "https",
              url.host == "api.animefire.one" || (url.host == "rexhwwqjmblsmwfyfnwo.supabase.co" && url.path == "/functions/v1/anime-api")
        else { throw Failure(message: "Endereço inválido") }
        let session = self.session
        let task = Task<Data, Error> {
            var req = URLRequest(url: url)
            req.setValue("application/json, text/plain", forHTTPHeaderField: "Accept")
            req.setValue("pt-BR,pt;q=0.9", forHTTPHeaderField: "Accept-Language")
            req.setValue("BetterAnime/52 (iOS; +app)", forHTTPHeaderField: "User-Agent")
            if url.host == "rexhwwqjmblsmwfyfnwo.supabase.co" {
                req.setValue(AppConfig.supabaseKey, forHTTPHeaderField: "apikey")
            }
            let (data, response) = try await session.data(for: req)
            let status = (response as? HTTPURLResponse)?.statusCode ?? 0
            if status == 429 {
                let wait = Double((response as? HTTPURLResponse)?.value(forHTTPHeaderField: "Retry-After") ?? "") ?? 60
                throw RateLimited(seconds: min(300, max(1, wait)))
            }
            guard status == 200 else { throw Failure(message: "Servidor respondeu \(status)") }
            guard data.count <= 4 * 1024 * 1024 else { throw Failure(message: "Resposta muito grande") }
            return data
        }
        inflight[endpoint] = task
        defer { inflight[endpoint] = nil }
        do {
            let data = try await task.value
            if data.count <= 768 * 1024 { cache[endpoint] = (Date(), data) }
            if cache.count > 64 { cache = cache.filter { Date().timeIntervalSince($0.value.0) < ttl } }
            return data
        } catch let r as RateLimited {
            limitedUntil = Date().addingTimeInterval(r.seconds)
            throw Failure(message: "Muitos pedidos agora. Tente de novo em instantes.")
        } catch let f as Failure {
            throw f
        } catch {
            if (error as? URLError)?.code == .notConnectedToInternet { throw Failure(message: "Sem internet") }
            if (error as? URLError)?.code == .timedOut { throw Failure(message: "Tempo de conexão esgotado") }
            throw Failure(message: "Falha de conexão")
        }
    }

    private struct RateLimited: Error { let seconds: Double }
}
