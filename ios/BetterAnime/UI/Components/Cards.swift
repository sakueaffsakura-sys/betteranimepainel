import SwiftUI

/// Capa vertical (2:3). Segurar abre o menu de contexto do iOS com prévia.
struct PosterCard: View {
    @Environment(AppModel.self) private var app
    let ref: CatalogRef
    var width: CGFloat = 118
    var badge: String = ""
    var showTitle = true

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            RemoteImage(url: ref.image, maxPixel: width * 3)
                .frame(width: width, height: width * 1.5)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(alignment: .topLeading) {
                    if !badge.isEmpty { Pill(text: badge, tint: Theme.accent.opacity(0.92)).padding(6) }
                }
                .overlay(alignment: .topTrailing) {
                    if app.isFavorite(ref) {
                        Image(systemName: "bookmark.fill").font(.caption).foregroundStyle(.white)
                            .padding(6).background(.black.opacity(0.45), in: Circle()).padding(6)
                    }
                }
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(.white.opacity(0.07), lineWidth: 1))
                .shadow(color: .black.opacity(0.35), radius: 8, y: 4)
            if showTitle {
                Text(ref.title).font(.footnote.weight(.medium)).foregroundStyle(.white.opacity(0.92))
                    .lineLimit(2, reservesSpace: true).frame(width: width, alignment: .leading)
            }
        }
        .contentShape(Rectangle())
        .contextMenu {
            Button { app.toggleFavorite(ref) } label: {
                Label(app.isFavorite(ref) ? "Tirar da minha lista" : "Adicionar à minha lista", systemImage: app.isFavorite(ref) ? "bookmark.slash" : "bookmark")
            }
            if let u = URL(string: AppConfig.site + ref.path) { ShareLink(item: u, subject: Text(ref.title)) { Label("Compartilhar", systemImage: "square.and.arrow.up") } }
        } preview: {
            RemoteImage(url: ref.image, maxPixel: 700).frame(width: 260, height: 390)
        }
    }
}

/// "Continuar assistindo": card largo com a barra de progresso.
struct ContinueCard: View {
    let entry: WatchEntry
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ZStack(alignment: .bottomLeading) {
                RemoteImage(url: entry.ref.image, maxPixel: 700)
                    .frame(width: 240, height: 135)
                LinearGradient(colors: [.clear, .black.opacity(0.85)], startPoint: .center, endPoint: .bottom)
                HStack(spacing: 8) {
                    Image(systemName: "play.fill").font(.caption.weight(.bold))
                        .frame(width: 30, height: 30).glass(cornerRadius: 15)
                    Text(entry.episode.season > 1 ? "T\(entry.episode.season) · Ep. \(entry.episode.number)" : "Episódio \(entry.episode.number)")
                        .font(.caption.weight(.semibold))
                }
                .foregroundStyle(.white).padding(10).padding(.bottom, 4)
                GeometryReader { g in
                    VStack { Spacer()
                        ZStack(alignment: .leading) {
                            Rectangle().fill(.white.opacity(0.25))
                            Rectangle().fill(Theme.accent).frame(width: g.size.width * entry.progress)
                        }.frame(height: 3)
                    }
                }
            }
            .frame(width: 240, height: 135)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            Text(entry.ref.title).font(.footnote.weight(.medium)).foregroundStyle(.white).lineLimit(1).frame(width: 240, alignment: .leading)
        }
    }
}

/// Lançamento: imagem do episódio (ou capa) com o número do episódio e o idioma.
struct ReleaseCard: View {
    let release: Release
    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            ZStack(alignment: .bottomLeading) {
                RemoteImage(url: release.still.isEmpty ? release.ref.image : release.still, maxPixel: 600)
                    .frame(width: 210, height: 118)
                LinearGradient(colors: [.clear, .black.opacity(0.8)], startPoint: .center, endPoint: .bottom)
                HStack {
                    Text(release.season > 1 ? "T\(release.season) E\(release.episode)" : "EP \(release.episode)")
                        .font(.caption.weight(.heavy)).foregroundStyle(.white)
                    Spacer()
                    if !release.language.isEmpty { Pill(text: release.language.replacingOccurrences(of: " & ", with: " · "), tint: .black.opacity(0.5)) }
                }
                .padding(8)
            }
            .frame(width: 210, height: 118)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            Text(release.ref.title).font(.footnote.weight(.medium)).foregroundStyle(.white).lineLimit(1).frame(width: 210, alignment: .leading)
            if let at = release.createdAt {
                Text(at, style: .relative).font(.caption2).foregroundStyle(Theme.faint)
            }
        }
    }
}

/// Fileira horizontal com rolagem que "encaixa" nos itens (sensação nativa do iOS 17).
struct Shelf<Item: Identifiable, Content: View>: View {
    let items: [Item]
    var spacing: CGFloat = 12
    @ViewBuilder let content: (Item) -> Content
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            LazyHStack(alignment: .top, spacing: spacing) {
                ForEach(items) { content($0) }
            }
            .scrollTargetLayout()
            .padding(.horizontal, 20)
        }
        .scrollTargetBehavior(.viewAligned)
    }
}
