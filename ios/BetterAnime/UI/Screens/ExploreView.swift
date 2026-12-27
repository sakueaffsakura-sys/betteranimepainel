import SwiftUI

@MainActor @Observable
final class ListModel {
    var items: [SearchHit] = []
    var genres: [String] = []
    var next: Int? = 1
    var loading = false
    var error: String?
    private var key = ""

    func reset(films: Bool, genre: String?) async {
        key = "\(films)|\(genre ?? "")"
        items = []; next = 1; error = nil
        await more(films: films, genre: genre)
    }

    func more(films: Bool, genre: String?) async {
        guard let page = next, !loading else { return }
        let myKey = "\(films)|\(genre ?? "")"
        loading = true
        defer { loading = false }
        do {
            let p = try await Catalog.list(films: films, genre: genre, page: page)
            guard myKey == key else { return }
            var seen = Set(items.map(\.ref.path))
            items += p.items.filter { seen.insert($0.ref.path).inserted }
            if genres.isEmpty && !p.genres.isEmpty { genres = p.genres }
            next = p.nextPage
        } catch { if items.isEmpty { self.error = error.localizedDescription }; next = nil }
    }
}

struct ExploreView: View {
    @State private var films = false
    @State private var genre: String?
    @State private var model = ListModel()
    @State private var calendar = false
    private let columns = [GridItem(.adaptive(minimum: 104, maximum: 150), spacing: 14)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Picker("", selection: $films) {
                    Text("Animes").tag(false)
                    Text("Filmes").tag(true)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 20)

                if !model.genres.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            chip("Todos", selected: genre == nil) { genre = nil }
                            ForEach(model.genres, id: \.self) { g in chip(g, selected: genre == g) { genre = g } }
                        }
                        .padding(.horizontal, 20)
                    }
                }

                if let e = model.error {
                    ErrorView(message: e) { Task { await model.reset(films: films, genre: genre) } }
                }
                LazyVGrid(columns: columns, spacing: 18) {
                    ForEach(model.items) { hit in
                        NavigationLink(value: hit.ref) {
                            GeometryReader { g in PosterCard(ref: hit.ref, width: g.size.width, badge: badge(hit.audio)) }
                                .aspectRatio(0.52, contentMode: .fit)
                        }
                        .buttonStyle(.plain)
                        .onAppear { if hit.id == model.items.last?.id { Task { await model.more(films: films, genre: genre) } } }
                    }
                }
                .padding(.horizontal, 20)
                if model.loading { ProgressView().tint(.white).frame(maxWidth: .infinity).padding() }
            }
            .padding(.vertical, 8)
        }
        .background(AppBackground())
        .navigationTitle("Explorar")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { calendar = true } label: { Label("Calendário", systemImage: "calendar") }
            }
        }
        .navigationDestination(isPresented: $calendar) { CalendarView() }
        .task { if model.items.isEmpty { await model.reset(films: films, genre: genre) } }
        .onChange(of: films) { _, _ in Task { await model.reset(films: films, genre: genre) } }
        .onChange(of: genre) { _, _ in Task { await model.reset(films: films, genre: genre) } }
        .refreshable { await model.reset(films: films, genre: genre) }
    }

    private func badge(_ audio: String) -> String {
        switch audio { case "Dublado": return "DUB"; case "Dublado & Legendado": return "DUB · LEG"; default: return "" }
    }

    private func chip(_ text: String, selected: Bool, _ run: @escaping () -> Void) -> some View {
        Button { withAnimation(.snappy) { run() }; Haptics.tap() } label: {
            Text(text).font(.subheadline.weight(.medium)).padding(.horizontal, 14).frame(height: 34)
                .background(selected ? AnyShapeStyle(Theme.brandGradient) : AnyShapeStyle(Color.white.opacity(0.08)), in: Capsule())
                .foregroundStyle(.white)
        }
        .buttonStyle(.plain)
    }
}

struct CalendarView: View {
    @State private var days: [[SchedulePick]] = []
    @State private var day = Calendar.current.component(.weekday, from: Date()) - 1
    @State private var error: String?
    private let names = ["Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"]

    var body: some View {
        VStack(spacing: 14) {
            HStack(spacing: 6) {
                ForEach(0..<7, id: \.self) { i in
                    Button { withAnimation(.snappy) { day = i } } label: {
                        VStack(spacing: 4) {
                            Text(names[i]).font(.caption.weight(.semibold))
                            Text("\(days.indices.contains(i) ? days[i].count : 0)").font(.caption2).foregroundStyle(day == i ? .white : Theme.faint)
                        }
                        .frame(maxWidth: .infinity).frame(height: 52)
                        .background(day == i ? AnyShapeStyle(Theme.brandGradient) : AnyShapeStyle(Color.white.opacity(0.06)),
                                    in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .foregroundStyle(.white)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)

            if let error { ErrorView(message: error) { Task { await load() } } }
            else if days.isEmpty { LoadingView() }
            else {
                List(days[day]) { pick in
                    NavigationLink(value: pick.ref) {
                        HStack(spacing: 14) {
                            RemoteImage(url: pick.ref.image, maxPixel: 200).frame(width: 52, height: 78)
                                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            VStack(alignment: .leading, spacing: 4) {
                                Text(pick.ref.title).font(.subheadline.weight(.semibold)).lineLimit(2)
                                HStack(spacing: 6) {
                                    if !pick.time.isEmpty { Label(pick.time, systemImage: "clock").font(.caption).foregroundStyle(Theme.dim) }
                                    if pick.newSeason { Pill(text: "Nova temporada", tint: Theme.accent.opacity(0.85)) }
                                }
                            }
                        }
                    }
                    .listRowBackground(Theme.surface)
                }
                .scrollContentBackground(.hidden)
                .overlay { if days[day].isEmpty { ContentUnavailableView("Nada neste dia", systemImage: "calendar.badge.exclamationmark") } }
            }
        }
        .background(AppBackground())
        .navigationTitle("Calendário")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
    }

    private func load() async {
        do { days = try await Catalog.schedule(); error = nil } catch { self.error = error.localizedDescription }
    }
}
