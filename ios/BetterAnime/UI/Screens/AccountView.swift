import SwiftUI

struct AccountView: View {
    @Environment(AppModel.self) private var app
    @State private var showEmail = false
    @State private var prompt: Prompt?
    @State private var input = ""
    @State private var vip = false
    @State private var banners = false
    @State private var suggestion = false
    @State private var password = false
    @State private var confirmLogout = false
    @State private var referral: String?
    @State private var web: URL?

    enum Prompt: String, Identifiable {
        case name, vipCode, invite, tv
        var id: String { rawValue }
        var title: String {
            switch self { case .name: "Seu nome"; case .vipCode: "Código VIP"; case .invite: "Código de convite"; case .tv: "Entrar na TV" }
        }
        var message: String {
            switch self {
            case .name: "É o nome que aparece nos comentários e nas salas."
            case .vipCode: "Digite o código que você ganhou (sorteio, promoção)."
            case .invite: "Digite o código de um amigo que te convidou."
            case .tv: "Digite o código de 6 letras que aparece na tela da TV."
            }
        }
    }

    var body: some View {
        List {
            Section { header }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)

            Section("Perfil") {
                Button { app.switchProfile() } label: { row("Trocar de perfil", "person.2.fill", .blue, detail: app.current?.name) }
                Button { input = app.user?.name ?? ""; prompt = .name } label: { row("Editar nome", "pencil", .orange) }
                Button { banners = true } label: { row("Capa do perfil", "photo.on.rectangle.angled", .purple) }
            }

            Section("VIP") {
                Button { vip = true } label: {
                    row(app.user?.isVip == true ? "Você é VIP" : "Conhecer o VIP", "crown.fill", Theme.gold,
                        detail: app.user?.validity.flatMap { $0 > Date() ? "até " + $0.formatted(date: .abbreviated, time: .omitted) : nil })
                }
                Button { input = ""; prompt = .vipCode } label: { row("Resgatar código VIP", "ticket.fill", .pink) }
                Button { input = ""; prompt = .invite } label: { row("Código de convite", "gift.fill", .green) }
                if let referral {
                    ShareLink(item: "Use meu código \(referral) no Better Anime: \(AppConfig.site)") {
                        row("Meu código: \(referral)", "square.and.arrow.up", .teal)
                    }
                }
            }

            Section("Mais") {
                Button { input = ""; prompt = .tv } label: { row("Entrar na TV com o código", "tv.fill", .indigo) }
                NavigationLink { NoticesView() } label: { row("Avisos", "bell.fill", .red, chevron: false) }
                Button { suggestion = true } label: { row("Enviar ideia ou pedido", "lightbulb.fill", .yellow) }
                ForEach(app.config.links.sorted(by: { $0.key < $1.key }), id: \.key) { item in
                    if let u = URL(string: item.value) { Link(destination: u) { row(item.key.capitalized, "link", .gray) } }
                }
            }

            Section("Conta") {
                Button { password = true } label: { row("Mudar senha", "key.fill", .gray) }
                Button { web = URL(string: "https://sakueaffsakura-sys.github.io/betteranimepainel/privacidade.html") } label: { row("Privacidade", "hand.raised.fill", .blue) }
                Button { web = URL(string: "https://sakueaffsakura-sys.github.io/betteranimepainel/excluir-conta.html") } label: { row("Excluir conta", "trash.fill", .red) }
                Button(role: .destructive) { confirmLogout = true } label: { Text("Sair da conta").frame(maxWidth: .infinity) }
            }
            Section {
                Text("Better Anime para iPhone · versão \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0") (\(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"))")
                    .font(.caption).foregroundStyle(Theme.faint).frame(maxWidth: .infinity)
            }.listRowBackground(Color.clear)
        }
        .scrollContentBackground(.hidden)
        .background(AppBackground())
        .navigationTitle("Conta")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await app.refreshUser(); referral = await Cloud.shared.myReferral() }
        .task { await app.refreshUser(); referral = await Cloud.shared.myReferral() }
        .alert(prompt?.title ?? "", isPresented: Binding(get: { prompt != nil }, set: { if !$0 { prompt = nil } }), presenting: prompt) { p in
            TextField(p == .tv ? "ABC123" : "", text: $input).textInputAutocapitalization(p == .name ? .words : .characters)
            Button("Cancelar", role: .cancel) {}
            Button("OK") { submit(p) }
        } message: { p in Text(p.message) }
        .confirmationDialog("Sair da conta neste iPhone?", isPresented: $confirmLogout, titleVisibility: .visible) {
            Button("Sair", role: .destructive) { Task { await app.signOut() } }
        }
        .sheet(isPresented: $vip) { NavigationStack { VipView() } }
        .sheet(isPresented: $banners) { BannerPicker() }
        .sheet(isPresented: $suggestion) { SuggestionSheet() }
        .sheet(isPresented: $password) { PasswordSheet() }
        .sheet(item: $web) { SafariView(url: $0).ignoresSafeArea() }
    }

    private var header: some View {
        VStack(spacing: 0) {
            ZStack(alignment: .bottomLeading) {
                Group {
                    if let b = app.user?.banner, !b.isEmpty { RemoteImage(url: b, maxPixel: 1200) }
                    else { Theme.brandGradient }
                }
                .frame(height: 150).frame(maxWidth: .infinity).clipped()
                LinearGradient(colors: [.clear, Theme.bg.opacity(0.9)], startPoint: .top, endPoint: .bottom).frame(height: 150)
            }
            HStack(alignment: .bottom, spacing: 14) {
                Avatar(url: app.current?.avatar ?? app.user?.avatar ?? "", name: app.user?.name ?? "", size: 84)
                    .overlay(Circle().stroke(Theme.bg, lineWidth: 4))
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(app.user?.name ?? "Visitante").font(.title2.weight(.bold)).lineLimit(1)
                        if app.user?.isVip == true { Image(systemName: "crown.fill").foregroundStyle(Theme.gold) }
                    }
                    HStack(spacing: 6) {
                        Text(showEmail ? (app.user?.email ?? "") : Self.mask(app.user?.email ?? ""))
                            .font(.footnote.monospaced()).foregroundStyle(Theme.dim).lineLimit(1)
                            .blur(radius: showEmail ? 0 : 1.2)
                        Button {
                            withAnimation { showEmail.toggle() }
                            if showEmail { Task { try? await Task.sleep(nanoseconds: 8_000_000_000); withAnimation { showEmail = false } } }
                        } label: { Image(systemName: showEmail ? "eye.slash" : "eye").font(.footnote) }
                        .buttonStyle(.plain).foregroundStyle(Theme.faint)
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 18).offset(y: -30).padding(.bottom, -22)
            HStack(spacing: 10) {
                stat("\(app.favorites.count)", "na lista")
                stat("\(app.history.count)", "assistindo")
                stat("\(app.completed.count)", "concluídos")
            }
            .padding(.horizontal, 16).padding(.bottom, 8)
        }
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) { Text(value).font(.title3.weight(.bold)); Text(label).font(.caption).foregroundStyle(Theme.dim) }
            .frame(maxWidth: .infinity).padding(.vertical, 12).glass(cornerRadius: 16)
    }

    private func row(_ title: String, _ icon: String, _ color: Color, detail: String? = nil, chevron: Bool = true) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(.white)
                .frame(width: 30, height: 30).background(color.gradient, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
            Text(title).foregroundStyle(.white)
            Spacer()
            if let detail { Text(detail).font(.subheadline).foregroundStyle(Theme.dim).lineLimit(1) }
            if chevron { Image(systemName: "chevron.right").font(.caption.weight(.bold)).foregroundStyle(Theme.faint) }
        }
        .contentShape(Rectangle())
    }

    /// Email escondido: "jo•••••@gm•••.com".
    static func mask(_ email: String) -> String {
        let parts = email.split(separator: "@", maxSplits: 1).map(String.init)
        guard parts.count == 2 else { return email.isEmpty ? "" : "•••••" }
        let user = parts[0], domain = parts[1]
        let dot = domain.lastIndex(of: ".")
        let host = dot.map { String(domain[..<$0]) } ?? domain
        let tld = dot.map { String(domain[$0...]) } ?? ""
        return String(user.prefix(2)) + String(repeating: "•", count: max(3, user.count - 2)) + "@" +
            String(host.prefix(2)) + String(repeating: "•", count: max(2, host.count - 2)) + tld
    }

    private func submit(_ p: Prompt) {
        let value = input.trimmed
        guard !value.isEmpty else { return }
        Task {
            do {
                switch p {
                case .name:
                    let n = String(value.prefix(30))
                    let reason = await Cloud.shared.nameAvailable(n)
                    if !reason.isEmpty { app.show(reason); return }
                    try await Cloud.shared.updateName(n); await app.refreshUser(); app.show("Nome atualizado")
                case .vipCode:
                    let r = try await Cloud.shared.redeemVip(value)
                    app.show(r.isEmpty || r == "ok" ? "VIP ativado! Aproveite." : r); await app.refreshUser()
                case .invite:
                    let r = try await Cloud.shared.useReferral(value)
                    app.show(r.isEmpty || r == "ok" ? "Código aplicado!" : r); await app.refreshUser()
                case .tv:
                    let r = try await Cloud.shared.approveTvLogin(value)
                    app.show(r.isEmpty || r == "ok" ? "Pronto! A TV vai entrar na sua conta." : r)
                }
                Haptics.success()
            } catch { app.show(error.localizedDescription) }
        }
    }
}

struct VipView: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var offer: VipOffer?
    @State private var error: String?
    @State private var paying: String?
    @State private var checkout: URL?

    var body: some View {
        ScrollView {
            VStack(spacing: 22) {
                VStack(spacing: 10) {
                    Image(systemName: "crown.fill").font(.system(size: 54)).foregroundStyle(Theme.gold.gradient)
                        .shadow(color: Theme.gold.opacity(0.5), radius: 20)
                    Text(offer?.title.isEmpty == false ? offer!.title : "Better Anime VIP").font(.largeTitle.weight(.heavy)).multilineTextAlignment(.center)
                    Text(offer?.subtitle.isEmpty == false ? offer!.subtitle : "Assista sem anúncios e apoie o app.")
                        .font(.subheadline).foregroundStyle(Theme.dim).multilineTextAlignment(.center)
                    if let v = app.user?.validity, v > Date() {
                        Label("VIP ativo até \(v.formatted(date: .long, time: .omitted))", systemImage: "checkmark.seal.fill")
                            .font(.subheadline.weight(.semibold)).foregroundStyle(.green).padding(.top, 4)
                    }
                }
                .padding(.top, 20)

                if let error { Text(error).foregroundStyle(.orange) }
                if offer == nil && error == nil { LoadingView() }
                ForEach(offer?.plans ?? []) { plan in
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text(plan.name).font(.title3.weight(.bold))
                            if !plan.badge.isEmpty { Pill(text: plan.badge, tint: Theme.gold.opacity(0.9)) }
                            Spacer()
                            VStack(alignment: .trailing) {
                                if let old = plan.oldPrice { Text(old.formatted(.currency(code: "BRL"))).font(.caption).strikethrough().foregroundStyle(Theme.faint) }
                                Text(plan.price.formatted(.currency(code: "BRL"))).font(.title3.weight(.heavy))
                            }
                        }
                        if !plan.note.isEmpty { Text(plan.note).font(.footnote).foregroundStyle(Theme.dim) }
                        ForEach(Array(plan.benefits.enumerated()), id: \.offset) { _, b in
                            Label(b.0, systemImage: b.1 ? "checkmark.circle.fill" : "xmark.circle").font(.subheadline)
                                .foregroundStyle(b.1 ? .white : Theme.faint)
                        }
                        Button { buy(plan) } label: {
                            ZStack { if paying == plan.id { ProgressView().tint(.black) } else { Text(plan.button).font(.headline) } }
                                .frame(maxWidth: .infinity).frame(height: 50)
                                .background(Theme.gold, in: RoundedRectangle(cornerRadius: 14, style: .continuous)).foregroundStyle(.black)
                        }
                        .buttonStyle(.plain).disabled(paying != nil)
                    }
                    .padding(18).glass(cornerRadius: 22)
                }
                if let o = offer, o.trialDays > 0, app.user?.isVip != true {
                    Button("Testar \(o.trialDays) dias grátis") {
                        Task {
                            let r = (try? await Cloud.shared.startTrial()) ?? "Não foi possível agora."
                            app.show(r.isEmpty || r == "ok" ? "Teste grátis ativado!" : r); await app.refreshUser()
                        }
                    }
                    .buttonStyle(.bordered).tint(.white)
                }
                if let terms = offer?.terms, !terms.isEmpty { Text(terms).font(.caption2).foregroundStyle(Theme.faint).multilineTextAlignment(.center) }
                Text("O pagamento abre no Mercado Pago, fora do app. Depois de pago, o VIP aparece aqui sozinho.")
                    .font(.caption).foregroundStyle(Theme.faint).multilineTextAlignment(.center)
            }
            .padding(20)
        }
        .background(AppBackground())
        .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { dismiss() } } }
        .task { do { offer = try await Cloud.shared.vipOffer() } catch { self.error = error.localizedDescription } }
        .sheet(item: $checkout, onDismiss: { Task { await app.refreshUser() } }) { SafariView(url: $0).ignoresSafeArea() }
    }

    private func buy(_ plan: VipPlan) {
        paying = plan.id
        Task {
            do { checkout = try await Cloud.shared.vipCheckout(plan: plan.id) }
            catch {
                if let link = offer?.buyLink, let u = URL(string: link) { checkout = u } else { app.show(error.localizedDescription) }
            }
            paying = nil
        }
    }
}

struct BannerPicker: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var urls: [String] = []
    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 160), spacing: 12)], spacing: 12) {
                    ForEach(urls, id: \.self) { u in
                        Button {
                            Task {
                                do { try await Cloud.shared.setBanner(u); await app.refreshUser(); Haptics.success(); dismiss() }
                                catch { app.show(error.localizedDescription) }
                            }
                        } label: {
                            RemoteImage(url: u, maxPixel: 700).frame(height: 92).clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(app.user?.banner == u ? Theme.accent : .clear, lineWidth: 3))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .overlay { if urls.isEmpty { LoadingView() } }
            .background(AppBackground())
            .navigationTitle("Capa do perfil").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { dismiss() } } }
            .task { urls = await Cloud.shared.bannerGallery() }
        }
    }
}

struct SuggestionSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var kind = "ideia"
    @State private var text = ""
    @State private var busy = false
    var body: some View {
        NavigationStack {
            Form {
                Picker("Tipo", selection: $kind) {
                    Text("Ideia").tag("ideia"); Text("Pedido de anime").tag("anime"); Text("Problema").tag("bug")
                }
                .pickerStyle(.segmented)
                Section("Mensagem") { TextEditor(text: $text).frame(minHeight: 140) }
            }
            .scrollContentBackground(.hidden).background(AppBackground())
            .navigationTitle("Fale com a gente").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Enviar") {
                        busy = true
                        Task {
                            do { try await Cloud.shared.sendSuggestion(kind: kind, body: text); app.show("Recebido, obrigado!"); dismiss() }
                            catch { app.show(error.localizedDescription) }
                            busy = false
                        }
                    }.disabled(busy || text.trimmed.count < 3)
                }
            }
        }
    }
}

struct PasswordSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    @State private var current = ""
    @State private var new = ""
    @State private var busy = false
    @State private var error: String?
    var body: some View {
        NavigationStack {
            Form {
                SecureField("Senha atual", text: $current).textContentType(.password)
                SecureField("Nova senha (6 ou mais)", text: $new).textContentType(.newPassword)
                if let error { Text(error).foregroundStyle(.orange) }
            }
            .scrollContentBackground(.hidden).background(AppBackground())
            .navigationTitle("Mudar senha").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Salvar") {
                        busy = true; error = nil
                        Task {
                            do {
                                try await Cloud.shared.changePassword(email: app.user?.email ?? "", current: current, new: new)
                                app.show("Senha alterada"); dismiss()
                            } catch { self.error = error.localizedDescription }
                            busy = false
                        }
                    }.disabled(busy || current.isEmpty || new.count < 6)
                }
            }
        }
    }
}

struct NoticesView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var notices: [Notice]?
    @State private var error: String?
    var body: some View {
        List {
            ForEach(notices ?? []) { n in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(n.about.isEmpty ? "Aviso" : n.about).font(.subheadline.weight(.semibold))
                        Spacer()
                        if let at = n.createdAt { Text(at, style: .relative).font(.caption2).foregroundStyle(Theme.faint) }
                    }
                    Text(n.message).font(.subheadline).foregroundStyle(Theme.dim)
                }
                .padding(.vertical, 4)
                .listRowBackground(Theme.surface)
            }
        }
        .scrollContentBackground(.hidden)
        .background(AppBackground())
        .overlay {
            if let error { ErrorView(message: error) { Task { await load() } } }
            else if notices == nil { LoadingView() }
            else if notices?.isEmpty == true { ContentUnavailableView("Nenhum aviso", systemImage: "bell.slash") }
        }
        .navigationTitle("Avisos")
        .refreshable { await load() }
        .task { await load() }
    }
    private func load() async {
        do { notices = try await Cloud.shared.notices(); error = nil } catch { self.error = error.localizedDescription }
    }
}
