# BetterAnime Painel

Painel admin do app BetterAnime, ligado ao Supabase (`rexhwwqjmblsmwfyfnwo`).

## Abrir
Ative o GitHub Pages (Settings → Pages → branch `main`, pasta `/`) ou abra `index.html` direto no navegador.
A **primeira conta criada** no painel vira administradora.

## Seções
- **Usuários**: nome, email, senha, id e validade VIP. Criar, editar, trocar senha, +30 dias VIP, apagar.
- **Notificações**: sobre + mensagem, para todos ou para um usuário. Aviso automático quando a conta fica VIP.
- **Unity Ads**: Game ID, Ad Unit e modo de teste (VIP não vê anúncio).
- **Atualização**: versionCode, aviso, obrigatória e envio do APK (bucket público `apk`).

## Banco
- `profiles` (id = usuário do Auth, name, email, validity, is_admin)
- `notifications` (about, message, kind geral/vip, user_id ou todos)
- `app_config` (linha única: Unity Ads, atualização, mensagem VIP)
- Função `admin-users` (criar usuário, trocar senha/email, apagar) — só para admin.

As senhas ficam no Supabase Auth, criptografadas; o painel pode trocar, mas não ver.

## APK automático
- `android/` — código do app (Kotlin/Compose).
- `.github/workflows/build-apk.yml` — compila o APK assinado a cada push em `android/` e publica no painel
  (versão nova, link do APK e aviso). Para escolher aviso/obrigatória: Actions → *Compilar e publicar APK* → *Run workflow*.
- O APK compilado também fica em *Artifacts* de cada execução.
- `download.html` — página pública com o botão de baixar a versão mais recente.
- A chave de assinatura fica no Supabase (tabela `ci_secrets`, sem acesso público) e só é entregue ao Actions
  deste repositório, validado pelo token OIDC do GitHub (função `ci`). Nada de senha no repositório.
