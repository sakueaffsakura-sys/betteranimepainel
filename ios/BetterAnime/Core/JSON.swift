import Foundation

/// JSON flexível (igual ao `optString`/`optInt` do Android): nunca quebra com campo ausente, nulo ou de outro tipo.
typealias JSON = [String: Any]

extension Dictionary where Key == String, Value == Any {
    func str(_ key: String) -> String {
        switch self[key] {
        case let s as String: return s
        case let n as NSNumber: return n.stringValue
        default: return ""
        }
    }
    func int(_ key: String) -> Int? {
        switch self[key] {
        case let n as NSNumber: return n.intValue
        case let s as String: return Int(s.trimmingCharacters(in: .whitespaces))
        default: return nil
        }
    }
    func double(_ key: String) -> Double? {
        switch self[key] {
        case let n as NSNumber: return n.doubleValue
        case let s as String: return Double(s)
        default: return nil
        }
    }
    func bool(_ key: String, _ fallback: Bool = false) -> Bool {
        switch self[key] {
        case let b as Bool: return b
        case let n as NSNumber: return n.boolValue
        case let s as String: return s == "true" || s == "1"
        default: return fallback
        }
    }
    func obj(_ key: String) -> JSON? { self[key] as? JSON }
    func arr(_ key: String) -> [JSON] { (self[key] as? [Any])?.compactMap { $0 as? JSON } ?? [] }
    func strings(_ key: String) -> [String] { (self[key] as? [Any])?.compactMap { $0 as? String } ?? [] }
    func isNull(_ key: String) -> Bool { self[key] == nil || self[key] is NSNull }
    /// Temporada: ausente ou nula vale 1 (como no Android).
    func seasonOrOne(_ key: String = "season") -> Int { isNull(key) ? 1 : (int(key) ?? 1) }
}

enum JSONTools {
    static func parse(_ data: Data) -> Any? { try? JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed]) }
    static func object(_ data: Data) -> JSON? { parse(data) as? JSON }
    static func array(_ data: Data) -> [JSON] { (parse(data) as? [Any])?.compactMap { $0 as? JSON } ?? [] }
    static func data(_ value: Any) -> Data { (try? JSONSerialization.data(withJSONObject: value, options: [])) ?? Data("{}".utf8) }
}

/// Datas ISO do Supabase e da API ("2026-12-18T10:00:00+00:00", "2026-12-18 10:00:00", "...Z", com ou sem frações).
enum ISODate {
    private static let withFraction: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]; return f
    }()
    private static let plain: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime]; return f
    }()
    private static let local: DateFormatter = {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = TimeZone(identifier: "UTC")
        f.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"; return f
    }()
    static func parse(_ raw: String) -> Date? {
        var v = raw.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: " ", with: "T")
        if v.isEmpty { return nil }
        // Supabase manda frações com 6 dígitos; o formatador aceita até 3 com segurança.
        if let dot = v.firstIndex(of: "."), let end = v[dot...].firstIndex(where: { $0 == "+" || $0 == "-" || $0 == "Z" }) {
            let frac = v[v.index(after: dot)..<end]
            if frac.count > 3 { v.replaceSubrange(v.index(after: dot)..<end, with: frac.prefix(3)) }
        }
        if let d = withFraction.date(from: v) ?? plain.date(from: v) { return d }
        return local.date(from: String(v.prefix(19)))
    }
    static func string(_ date: Date) -> String { withFraction.string(from: date) }
}

extension String {
    /// Sem acento, minúsculo e com espaços simples: compara títulos na busca.
    var folded: String {
        folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "pt_BR"))
            .lowercased().split(whereSeparator: { $0.isWhitespace }).joined(separator: " ")
    }
    func matches(_ pattern: String) -> Bool { range(of: "^(?:\(pattern))$", options: .regularExpression) != nil }
    var urlQueryEncoded: String { addingPercentEncoding(withAllowedCharacters: .urlQueryValueAllowed) ?? self }
}

extension StringProtocol {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}

extension CharacterSet {
    static let urlQueryValueAllowed: CharacterSet = {
        var set = CharacterSet.urlQueryAllowed
        set.remove(charactersIn: "&+=?#/")
        return set
    }()
}
