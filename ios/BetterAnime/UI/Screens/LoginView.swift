import SwiftUI

struct LoginView: View {
    @Environment(AppModel.self) private var app
    @State private var creating = false
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?
    @State private var showPassword = false
    @FocusState private var field: Field?
    enum Field { case name, email, password }

    var body: some View {
        ScrollView {
            VStack(spacing: 26) {
                Spacer(minLength: 40)
                VStack(spacing: 14) {
                    Image("Logo").resizable().frame(width: 92, height: 92)
                        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                        .shadow(color: Theme.accent.opacity(0.5), radius: 24, y: 8)
                    Text("Better Anime").font(.largeTitle.weight(.heavy)).foregroundStyle(.white)
                    Text(creating ? "Crie sua conta e leve sua lista para todo lugar." : "Entre para continuar de onde parou.")
                        .font(.subheadline).foregroundStyle(Theme.dim).multilineTextAlignment(.center)
                }

                Picker("", selection: $creating.animation(.snappy)) {
                    Text("Entrar").tag(false)
                    Text("Criar conta").tag(true)
                }
                .pickerStyle(.segmented)

                VStack(spacing: 12) {
                    if creating {
                        input("Seu nome", text: $name, icon: "person.fill", field: .name)
                            .textContentType(.name)
                            .transition(.move(edge: .top).combined(with: .opacity))
                    }
                    input("Email", text: $email, icon: "envelope.fill", field: .email)
                        .textContentType(.emailAddress).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                    HStack(spacing: 12) {
                        Image(systemName: "lock.fill").foregroundStyle(Theme.faint).frame(width: 22)
                        Group {
                            if showPassword { TextField("Senha", text: $password) } else { SecureField("Senha", text: $password) }
                        }
                        .textContentType(creating ? .newPassword : .password)
                        .focused($field, equals: .password)
                        .submitLabel(.go).onSubmit(submit)
                        Button { showPassword.toggle() } label: { Image(systemName: showPassword ? "eye.slash" : "eye").foregroundStyle(Theme.faint) }
                    }
                    .padding(.horizontal, 16).frame(height: 54)
                    .glass(cornerRadius: 16)
                }
                .autocorrectionDisabled()

                if let error {
                    Label(error, systemImage: "exclamationmark.triangle.fill").font(.footnote).foregroundStyle(.orange)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                Button(action: submit) {
                    ZStack {
                        if busy { ProgressView().tint(.white) }
                        else { Text(creating ? "Criar conta" : "Entrar").font(.headline) }
                    }
                    .frame(maxWidth: .infinity).frame(height: 54)
                    .background(Theme.brandGradient, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .foregroundStyle(.white)
                }
                .disabled(busy)
                .shadow(color: Theme.accent.opacity(0.4), radius: 14, y: 6)

                Text("A mesma conta do app Android e do site betteranime.org.")
                    .font(.caption).foregroundStyle(Theme.faint).multilineTextAlignment(.center)
                Spacer(minLength: 20)
            }
            .padding(.horizontal, 26)
            .frame(maxWidth: 520)
            .frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    private func input(_ title: String, text: Binding<String>, icon: String, field f: Field) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(Theme.faint).frame(width: 22)
            TextField(title, text: text).focused($field, equals: f).submitLabel(.next)
                .onSubmit { field = f == .name ? .email : .password }
        }
        .padding(.horizontal, 16).frame(height: 54)
        .glass(cornerRadius: 16)
    }

    private func submit() {
        error = nil
        guard email.contains("@"), password.count >= 6 else { error = "Digite um email válido e uma senha com 6 ou mais caracteres."; return }
        if creating && name.trimmed.count < 2 { error = "Digite seu nome."; return }
        busy = true; field = nil
        Task {
            do {
                if creating { try await app.signUp(name: name, email: email, password: password) }
                else { try await app.signIn(email: email, password: password) }
                Haptics.success()
            } catch { self.error = error.localizedDescription }
            busy = false
        }
    }
}
