import SwiftUI
import UIKit
import ImageIO

enum Theme {
    static let bg = Color(red: 0.043, green: 0.043, blue: 0.071)          // #0B0B12
    static let surface = Color(red: 0.094, green: 0.098, blue: 0.137)     // #181923
    static let surfaceHigh = Color(red: 0.137, green: 0.141, blue: 0.192) // #232431
    static let accent = Color(red: 0.302, green: 0.502, blue: 1.0)        // #4D80FF
    static let accentDeep = Color(red: 0.102, green: 0.192, blue: 0.565)  // #1A3190 (azul do Android)
    static let gold = Color(red: 1.0, green: 0.78, blue: 0.27)
    static let live = Color(red: 1.0, green: 0.23, blue: 0.29)
    static let dim = Color.white.opacity(0.62)
    static let faint = Color.white.opacity(0.38)
    static let corner: CGFloat = 14

    static var brandGradient: LinearGradient {
        LinearGradient(colors: [Color(red: 0.36, green: 0.55, blue: 1), Color(red: 0.42, green: 0.27, blue: 0.98)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

/// Fundo do app: escuro com um brilho azul suave no topo.
struct AppBackground: View {
    var body: some View {
        ZStack {
            Theme.bg
            RadialGradient(colors: [Theme.accent.opacity(0.22), .clear], center: .init(x: 0.15, y: -0.05), startRadius: 10, endRadius: 520)
            RadialGradient(colors: [Color.purple.opacity(0.14), .clear], center: .init(x: 1.0, y: 0.0), startRadius: 10, endRadius: 420)
        }
        .ignoresSafeArea()
    }
}

extension View {
    /// Vidro do iOS (no iOS 26 usa o "Liquid Glass"; antes, o material translúcido).
    @ViewBuilder func glass(cornerRadius: CGFloat = 22) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            self.glassEffect(.regular, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        } else {
            self.background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        }
        #else
        self.background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        #endif
    }

    func card(_ radius: CGFloat = Theme.corner) -> some View {
        self.background(Theme.surface, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
    }
}

// MARK: Imagens (cache em memória e no disco, reduzidas ao tamanho da tela)

final class ImagePipeline {
    static let shared = ImagePipeline()
    private let memory = NSCache<NSString, UIImage>()
    private let session: URLSession
    private var running: [String: Task<UIImage?, Never>] = [:]
    private let lock = NSLock()

    init() {
        memory.totalCostLimit = 120 * 1024 * 1024
        let c = URLSessionConfiguration.default
        c.urlCache = URLCache(memoryCapacity: 16 * 1024 * 1024, diskCapacity: 400 * 1024 * 1024)
        c.requestCachePolicy = .returnCacheDataElseLoad
        c.timeoutIntervalForRequest = 15
        session = URLSession(configuration: c)
    }

    func cached(_ url: String, _ maxPixel: CGFloat) -> UIImage? { memory.object(forKey: "\(url)#\(Int(maxPixel))" as NSString) }

    func load(_ url: String, maxPixel: CGFloat) async -> UIImage? {
        let key = "\(url)#\(Int(maxPixel))"
        if let hit = memory.object(forKey: key as NSString) { return hit }
        lock.lock()
        if let task = running[key] { lock.unlock(); return await task.value }
        let session = self.session
        let task = Task<UIImage?, Never>.detached(priority: .userInitiated) {
            guard let u = URL(string: url), let (data, _) = try? await session.data(from: u) else { return nil }
            return Self.downsample(data, maxPixel: maxPixel)
        }
        running[key] = task
        lock.unlock()
        let image = await task.value
        lock.lock(); running[key] = nil; lock.unlock()
        if let image { memory.setObject(image, forKey: key as NSString, cost: Int(image.size.width * image.size.height * image.scale * image.scale * 4)) }
        return image
    }

    private static func downsample(_ data: Data, maxPixel: CGFloat) -> UIImage? {
        let opts = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let src = CGImageSourceCreateWithData(data as CFData, opts) else { return UIImage(data: data) }
        let thumb = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceShouldCacheImmediately: true,
                     kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: maxPixel] as CFDictionary
        guard let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, thumb) else { return UIImage(data: data) }
        return UIImage(cgImage: cg)
    }
}

/// Imagem da internet com fundo de carregamento e entrada suave.
struct RemoteImage: View {
    let url: String
    var maxPixel: CGFloat = 600
    var contentMode: ContentMode = .fill
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            if let image {
                Image(uiImage: image).resizable().aspectRatio(contentMode: contentMode)
                    .transition(.opacity)
            } else {
                Rectangle().fill(Theme.surfaceHigh)
                    .overlay(Image(systemName: "photo").font(.title3).foregroundStyle(Theme.faint).opacity(url.isEmpty ? 1 : 0))
            }
        }
        .clipped()
        .task(id: url) {
            guard !url.isEmpty else { image = nil; return }
            if let hit = ImagePipeline.shared.cached(url, maxPixel) { image = hit; return }
            let loaded = await ImagePipeline.shared.load(url, maxPixel: maxPixel)
            withAnimation(.easeOut(duration: 0.25)) { image = loaded }
        }
    }
}

struct Avatar: View {
    let url: String
    var name: String = ""
    var size: CGFloat = 40
    var body: some View {
        ZStack {
            if url.hasPrefix("https://") { RemoteImage(url: url, maxPixel: size * 3) }
            else {
                Theme.brandGradient
                Text(String(name.prefix(1)).uppercased()).font(.system(size: size * 0.42, weight: .bold, design: .rounded)).foregroundStyle(.white)
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(.white.opacity(0.12), lineWidth: 1))
    }
}

/// Aviso rápido que sobe do rodapé.
struct ToastView: View {
    let text: String
    var body: some View {
        Text(text).font(.subheadline.weight(.semibold)).foregroundStyle(.white)
            .padding(.horizontal, 18).padding(.vertical, 12)
            .glass(cornerRadius: 22)
            .shadow(color: .black.opacity(0.3), radius: 12, y: 6)
    }
}

struct Pill: View {
    let text: String
    var tint: Color = .white.opacity(0.14)
    var body: some View {
        Text(text).font(.caption.weight(.semibold)).foregroundStyle(.white)
            .padding(.horizontal, 9).padding(.vertical, 4)
            .background(tint, in: Capsule())
    }
}

struct SectionTitle: View {
    let title: String
    var action: (() -> Void)? = nil
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(.title3.weight(.bold)).foregroundStyle(.white)
            Spacer()
            if let action {
                Button(action: action) { HStack(spacing: 3) { Text("Ver tudo"); Image(systemName: "chevron.right") }.font(.subheadline.weight(.medium)) }
                    .tint(Theme.accent)
            }
        }
        .padding(.horizontal, 20)
    }
}

struct LoadingView: View {
    var text = "Carregando…"
    var body: some View {
        VStack(spacing: 12) { ProgressView().tint(.white); Text(text).font(.footnote).foregroundStyle(Theme.dim) }
            .frame(maxWidth: .infinity, minHeight: 220)
    }
}

struct ErrorView: View {
    let message: String
    var retry: (() -> Void)?
    var body: some View {
        ContentUnavailableView {
            Label("Não deu para carregar", systemImage: "wifi.exclamationmark")
        } description: { Text(message) } actions: {
            if let retry { Button("Tentar de novo", action: retry).buttonStyle(.borderedProminent).tint(Theme.accent) }
        }
    }
}

extension Double {
    /// 1h 05min / 23min
    var clock: String {
        guard isFinite, self > 0 else { return "0:00" }
        let s = Int(self), h = s / 3600, m = (s % 3600) / 60, sec = s % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, sec) : String(format: "%d:%02d", m, sec)
    }
}

enum Haptics {
    static func tap() { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
    static func success() { UINotificationFeedbackGenerator().notificationOccurred(.success) }
}
