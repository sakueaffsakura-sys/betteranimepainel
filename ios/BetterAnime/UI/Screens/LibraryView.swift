import SwiftUI

struct LibraryView: View {
    @Environment(AppModel.self) private var app
    @Environment(Router.self) private var router
    @State private var tab = 0
    @State private var confirmClear = false
    @State private var open: CatalogRef?
    private let columns = [GridItem(.adaptive(minimum: 104, maximum: 150), spacing: 14)]

    var body: some View {
        VStack(spacing: 12) {
            Picker("", selection: $tab) {
                Text("Minha lista").tag(0)
                Text("Histórico").tag(1)
                Text("Concluídos").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 20)

            switch tab {
            case 0: grid(app.favorites, empty: ("Sua lista está vazia", "bookmark", "Toque em + numa obra para guardar aqui."))
            case 1: history
            default: grid(app.completed, empty: ("Nada concluído ainda", "checkmark.circle", "Marque uma obra como concluída na tela dela."))
            }
        }
        .background(AppBackground())
        .navigationTitle("Minha lista")
        .toolbar {
            if tab == 1 && !app.history.isEmpty {
                ToolbarItem(placement: .topBarTrailing) { Button("Limpar", role: .destructive) { confirmClear = true } }
            }
        }
        .confirmationDialog("Apagar todo o histórico deste perfil?", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("Apagar histórico", role: .destructive) { app.clearHistory() }
        }
        .refreshable { await app.syncLibrary() }
        .navigationDestination(item: $open) { DetailView(ref: $0) }
    }

    @ViewBuilder private func grid(_ refs: [CatalogRef], empty: (String, String, String)) -> some View {
        if refs.isEmpty {
            ContentUnavailableView(empty.0, systemImage: empty.1, description: Text(empty.2)).frame(maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVGrid(columns: columns, spacing: 18) {
                    ForEach(refs) { r in
                        NavigationLink(value: r) {
                            GeometryReader { g in PosterCard(ref: r, width: g.size.width) }.aspectRatio(0.52, contentMode: .fit)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20).padding(.vertical, 8)
            }
        }
    }

    @ViewBuilder private var history: some View {
        let list = app.history.sorted { $0.time > $1.time }
        if list.isEmpty {
            ContentUnavailableView("Nada assistido ainda", systemImage: "clock", description: Text("Os episódios que você assistir aparecem aqui.")).frame(maxHeight: .infinity)
        } else {
            List {
                ForEach(list) { e in
                    Button {
                        router.play = PlayRequest(ref: e.ref, episode: e.episode, startAt: e.progress < 0.95 ? e.position : 0, language: e.language)
                    } label: {
                        HStack(spacing: 14) {
                            RemoteImage(url: e.ref.image, maxPixel: 200).frame(width: 54, height: 80)
                                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            VStack(alignment: .leading, spacing: 5) {
                                Text(e.ref.title).font(.subheadline.weight(.semibold)).lineLimit(2)
                                Text("\(e.episode.season > 1 ? "T\(e.episode.season) · " : "")Episódio \(e.episode.number) · \(e.language)")
                                    .font(.caption).foregroundStyle(Theme.dim)
                                ProgressView(value: e.progress).tint(Theme.accent)
                                Text(e.time, style: .relative).font(.caption2).foregroundStyle(Theme.faint)
                            }
                        }
                    }
                    .listRowBackground(Theme.surface)
                    .swipeActions {
                        Button(role: .destructive) { app.removeHistory(e) } label: { Label("Apagar", systemImage: "trash") }
                        Button { open = e.ref } label: { Label("Obra", systemImage: "info.circle") }.tint(Theme.accent)
                    }
                }
            }
            .scrollContentBackground(.hidden)
        }
    }
}
