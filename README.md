# BetterAnime Painel

Painel admin do app BetterAnime, ligado ao Supabase (`rexhwwqjmblsmwfyfnwo`).

## Abrir
Ative o GitHub Pages (Settings → Pages → branch `main`, pasta `/`) ou abra `index.html` direto no navegador.
A **primeira conta criada** no painel vira administradora.

## Como o painel está organizado
```
index.html              só o HTML das telas (seções e janelas)
painel/css/painel.css   todos os estilos (tema azul, menu, cartões, tabelas, celular)
painel/js/              o código, um arquivo por parte do painel, carregados nesta ordem:
  01-base.js              Supabase, rede (barra de carregamento, tempo limite), ajudantes, login e entrada
  02-acesso.js            o que cada cargo da equipe vê (moderador, uploader, parceiro)
  03-fila.js              fila de envio e sugestões dos usuários
  04-vip.js               VIP, códigos, tela de assinatura e Mercado Pago
  05-equipe-parceiros.js  equipe e parceiros
  06-navegacao.js         abas, menu, busca no menu e carregamento de cada aba
  07-visao-geral.js       página inicial do admin
  08-usuarios.js          usuários
  09-anuncios-estatisticas.js  avisos de anúncios e estatísticas
  10-aberturas.js         pular abertura
  11-obras.js             obras, players e a tela de detalhes da obra
  12-pcloud.js            pCloud (pastas, vários links, pastas salvas)
  13-catalogo.js          bloqueios e obras próprias
  14-tmdb.js              TMDB (busca pelo servidor com a chave salva)
  15-sistema.js           registro, manutenção, backup e falhas do app
  16-moderacao.js         comentários, reportes e notificações
  17-aparencia.js         aparência do app e do site
  18-chaves-config.js     chaves e configuração
  19-perfil-imagens.js    fotos de perfil e banners
  20-em-massa.js          fotos em massa por link ou pasta
  21-downloads.js         botão de baixar
  22-central-envio.js     Central de envio (tela do uploader)
  99-iniciar.js           começa o painel depois que tudo carregou
```
Ao mudar um arquivo do painel, aumente o `?v=` nas linhas `<script>`/`<link>` do `index.html`
para o navegador não usar a versão antiga guardada.

## Equipe e TMDB
- **Uploader** entra na **Central de envio**: uma busca só (catálogo, obras próprias e TMDB), atalhos, a fila e os envios dele.
- O **TMDB** é usado pela função `tmdb` do Supabase com a chave salva pelo admin (aba Catálogo).
  A equipe busca no TMDB sem ver a chave; só admin e quem tem a aba "Obras e catálogo" podem usar.
- Cada player e obra própria guarda quem subiu (`created_by`): aparece em "Seus envios" e, para o admin, em "Envios da equipe".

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
