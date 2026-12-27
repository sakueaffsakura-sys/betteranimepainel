import SwiftUI

struct ProfilePickerView: View {
    @Environment(AppModel.self) private var app
    @State private var editing = false
    @State private var pinFor: ViewerProfile?
    @State private var edit: ViewerProfile?
    @State private var creating = false
    @AppStorage("remember_profile") private var remember = false

    private let columns = [GridItem(.adaptive(minimum: 110, maximum: 150), spacing: 22)]

    var body: some View {
        VStack(spacing: 28) {
            Spacer()
            Text(editing ? "Gerenciar perfis" : "Quem vai assistir?").font(.title.weight(.bold)).foregroundStyle(.white)
            LazyVGrid(columns: columns, spacing: 26) {
                ForEach(app.profiles) { p in
                    Button { tap(p) } label: { tile(p) }.buttonStyle(.plain)
                }
                if app.profiles.count < 5 {
                    Button { creating = true } label: {
                        VStack(spacing: 10) {
                            Image(systemName: "plus").font(.largeTitle.weight(.light)).foregroundStyle(.white)
                                .frame(width: 96, height: 96).glass(cornerRadius: 24)
                            Text("Adicionar").font(.subheadline).foregroundStyle(Theme.dim)
                        }
                    }.buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 30)
            .frame(maxWidth: 620)
            Toggle("Lembrar este perfil neste iPhone", isOn: $remember).font(.footnote).foregroundStyle(Theme.dim)
                .padding(.horizontal, 40).frame(maxWidth: 420)
            Button(editing ? "Concluído" : "Gerenciar perfis") { withAnimation(.snappy) { editing.toggle() } }
                .font(.headline).padding(.horizontal, 22).padding(.vertical, 12).glass(cornerRadius: 20).foregroundStyle(.white)
            Spacer()
            Button("Sair da conta", role: .destructive) { Task { await app.signOut() } }.font(.footnote)
                .padding(.bottom, 20)
        }
        .sheet(item: $pinFor) { p in PinSheet(profile: p) }
        .sheet(item: $edit) { p in ProfileEditor(profile: p) }
        .sheet(isPresented: $creating) { ProfileEditor(profile: nil) }
    }

    private func tile(_ p: ViewerProfile) -> some View {
        VStack(spacing: 10) {
            ZStack {
                Avatar(url: p.avatar, name: p.name, size: 96)
                    .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                if editing {
                    RoundedRectangle(cornerRadius: 24, style: .continuous).fill(.black.opacity(0.45)).frame(width: 96, height: 96)
                    Image(systemName: "pencil").font(.title2.weight(.semibold)).foregroundStyle(.white)
                }
            }
            .frame(width: 96, height: 96)
            .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
            .shadow(color: .black.opacity(0.4), radius: 10, y: 5)
            HStack(spacing: 4) {
                Text(p.name).font(.subheadline.weight(.medium)).foregroundStyle(.white).lineLimit(1)
                if p.hasPin { Image(systemName: "lock.fill").font(.caption2).foregroundStyle(Theme.dim) }
            }
        }
    }

    private func tap(_ p: ViewerProfile) {
        Haptics.tap()
        if editing { edit = p; return }
        if p.hasPin { pinFor = p } else { Task { await app.choose(p) } }
    }
}

/// Teclado numérico da senha do perfil (4 dígitos), no estilo da tela de bloqueio do iPhone.
struct PinSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let profile: ViewerProfile
    @State private var pin = ""
    @State private var wrong = false
    @State private var checking = false

    var body: some View {
        VStack(spacing: 26) {
            Avatar(url: profile.avatar, name: profile.name, size: 64).padding(.top, 30)
            Text("Senha de \(profile.name)").font(.title3.weight(.semibold))
            HStack(spacing: 18) {
                ForEach(0..<4, id: \.self) { i in
                    Circle().fill(i < pin.count ? Color.white : .clear).overlay(Circle().stroke(.white, lineWidth: 1.5)).frame(width: 14, height: 14)
                }
            }
            .modifier(Shake(animatableData: wrong ? 1 : 0))
            LazyVGrid(columns: Array(repeating: GridItem(.fixed(78), spacing: 22), count: 3), spacing: 18) {
                ForEach(["1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"], id: \.self) { k in
                    if k.isEmpty { Color.clear.frame(width: 78, height: 78) }
                    else {
                        Button { press(k) } label: {
                            Group { if k == "⌫" { Image(systemName: "delete.left") } else { Text(k) } }
                                .font(.title.weight(.regular)).frame(width: 78, height: 78)
                                .background(k == "⌫" ? Color.clear : Color.white.opacity(0.12), in: Circle())
                        }
                        .buttonStyle(.plain).disabled(checking)
                    }
                }
            }
            Spacer()
        }
        .foregroundStyle(.white)
        .presentationDetents([.large])
        .presentationBackground(.ultraThinMaterial)
    }

    private func press(_ k: String) {
        Haptics.tap()
        if k == "⌫" { if !pin.isEmpty { pin.removeLast() }; return }
        guard pin.count < 4 else { return }
        pin += k
        if pin.count == 4 {
            checking = true
            Task {
                if await app.checkPin(profile, pin) { dismiss(); await app.choose(profile) }
                else {
                    withAnimation(.default) { wrong = true }
                    UINotificationFeedbackGenerator().notificationOccurred(.error)
                    try? await Task.sleep(nanoseconds: 450_000_000)
                    wrong = false; pin = ""
                }
                checking = false
            }
        }
    }
}

struct Shake: GeometryEffect {
    var animatableData: CGFloat
    func effectValue(size: CGSize) -> ProjectionTransform {
        ProjectionTransform(CGAffineTransform(translationX: 10 * sin(animatableData * .pi * 6), y: 0))
    }
}

/// Criar ou editar um perfil: nome, foto da galeria do painel e senha.
struct ProfileEditor: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let profile: ViewerProfile?
    @State private var name = ""
    @State private var avatar = ""
    @State private var groups: [AvatarGroup] = []
    @State private var busy = false
    @State private var error: String?
    @State private var newPin = ""
    @State private var confirmDelete = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack { Spacer(); Avatar(url: avatar, name: name, size: 96); Spacer() }.listRowBackground(Color.clear)
                    TextField("Nome do perfil", text: $name).textInputAutocapitalization(.words)
                }
                ForEach(groups) { g in
                    Section(g.name.isEmpty ? "Fotos" : g.name) {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: 12) {
                                ForEach(g.urls, id: \.self) { u in
                                    Button { avatar = u; Haptics.tap() } label: {
                                        Avatar(url: u, size: 64).overlay(Circle().stroke(avatar == u ? Theme.accent : .clear, lineWidth: 3))
                                    }.buttonStyle(.plain)
                                }
                            }.padding(.vertical, 6)
                        }
                    }
                }
                if let p = profile {
                    if !p.hasPin {
                        Section {
                            SecureField("Senha de 4 números (opcional)", text: $newPin).keyboardType(.numberPad)
                        } header: { Text("Senha do perfil") } footer: { Text("Com senha, o perfil pede os 4 números ao ser escolhido.") }
                    }
                    if p.id != app.user?.id {
                        Section { Button("Apagar perfil", role: .destructive) { confirmDelete = true } }
                    }
                }
                if let error { Section { Text(error).foregroundStyle(.orange) } }
            }
            .scrollContentBackground(.hidden)
            .background(AppBackground())
            .navigationTitle(profile == nil ? "Novo perfil" : "Editar perfil")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Salvar") { save() }.disabled(busy || name.trimmed.isEmpty)
                }
            }
            .confirmationDialog("Apagar este perfil e a lista dele?", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Apagar", role: .destructive) {
                    Task {
                        if let p = profile { try? await Cloud.shared.deleteViewerProfile(id: p.id) }
                        await app.reloadProfiles(); dismiss()
                    }
                }
            }
            .task {
                name = profile?.name ?? ""; avatar = profile?.avatar ?? ""
                groups = await Cloud.shared.avatarGallery()
                if avatar.isEmpty { avatar = groups.first?.urls.first ?? "" }
            }
        }
    }

    private func save() {
        busy = true; error = nil
        Task {
            do {
                let n = String(name.trimmed.prefix(30))
                if let p = profile {
                    try await Cloud.shared.updateViewerProfile(id: p.id, name: n, avatar: avatar)
                    if !newPin.isEmpty && !p.hasPin {
                        guard newPin.matches("[0-9]{4}") else { throw CloudError(message: "A senha precisa ter 4 números.") }
                        _ = try await Cloud.shared.setPin(profile: p.id, pin: newPin, current: nil)
                    }
                } else {
                    _ = try await Cloud.shared.createViewerProfile(name: n, avatar: avatar)
                }
                await app.reloadProfiles()
                dismiss()
            } catch { self.error = error.localizedDescription }
            busy = false
        }
    }
}
