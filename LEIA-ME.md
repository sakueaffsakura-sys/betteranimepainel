# Better Anime — site + painel em PHP e MySQL

Site completo do Better Anime, com o painel dentro dele (`/admin`). Roda em qualquer hospedagem cPanel com PHP 8.1 ou mais novo e MySQL/MariaDB. Não precisa de Node, Composer nem SSH.

## O que tem

**Site:**
- Home com destaques, Continue assistindo, calendário da semana, salas ao vivo e fileiras do catálogo.
- Listas de Animes, Filmes e Todos, com filtro por gênero e áudio, e Lançamentos.
- Busca com sugestões e anime aleatório.
- Página do anime: temporadas, procurar episódio, inverter ordem, marcar visto, Minha lista, Completo, trailer e compartilhar.
- Player próprio:
  - HLS e MP4, com troca de qualidade e velocidade;
  - pular abertura e próximo episódio automático;
  - continua de onde parou;
  - atalhos de teclado, tela cheia, janela flutuante e toque duplo no celular;
  - idiomas Legendado e Dublado.
- Players do painel: vídeo direto, embed e pCloud (MP4 direto ou M3U8 repassado).
- Comentários com respostas, spoiler e curtidas, além de nota do episódio e aviso de "Problema no vídeo".
- Contas:
  - criar conta, entrar, "continuar conectado" e esqueci a senha por e-mail;
  - trocar senha e e-mail, apagar conta.
- Perfis "Quem vai assistir" (até 5, com PIN e foto da galeria). Cada perfil tem a própria lista e o próprio histórico.
- Perfil público com banner, selo de verificado, seguir, bloquear e denunciar, mais a página Amigos.
- Assistir junto: salas sincronizadas com o dono, chat, lista de quem está na sala e troca de episódio.
- VIP: planos, Mercado Pago (Checkout Pro com webhook), teste grátis, códigos VIP e parceiros com comissão.
- Ranking, Ajuda, Contato com sugestões e pedidos, Termos, Privacidade, sitemap e modo manutenção.

**Painel (`/admin`):**
- Início com números e gráfico.
- Usuários: buscar, VIP, verificado, suspender, senha, avisos e apagar.
- Avisos para todos ou para uma pessoa, inclusive agendados.
- Catálogo: bloquear obras, obras próprias com importação do TMDB, aberturas.
- Episódios e players: um por vez ou em lote.
- Pastas do pCloud, que viram episódios sozinhas.
- Comentários e palavras proibidas.
- Denúncias e sugestões.
- Galeria de fotos de perfil e banners.
- VIP: planos, chaves do Mercado Pago (criptografadas), códigos e pagamentos.
- Parceiros e salas.
- Aparência do site: logo, cor, fundo, neve, aviso do app, manutenção, redes e e-mail/SMTP.
- App e anúncios.
- Equipe, com permissão por aba.
- Registro de tudo que a equipe faz.
- Sistema: cron, backup do banco, limpar cache e e-mail de teste.

## Instalar no cPanel (uns 10 minutos)

1. **PHP:** em "Selecionar versão do PHP", escolha **8.2 ou 8.3**. Ligue as extensões `pdo_mysql`, `curl`, `mbstring`, `fileinfo`, `openssl` e `sodium` (geralmente já vêm ligadas).
2. **Banco:** em "Bancos de dados MySQL":
   - crie um banco (ex.: `usuario_betteranime`);
   - crie um usuário com senha forte;
   - em "Adicionar usuário ao banco", marque **TODOS OS PRIVILÉGIOS**.
3. **Arquivos:** no Gerenciador de Arquivos, abra `public_html`, envie o **zip** e clique em **Extrair**. Todos os arquivos (index.php, app, assets…) precisam ficar direto dentro de `public_html`.
4. **SSL:** em "SSL/TLS Status", rode o **AutoSSL** para ter `https://`.
5. **Instalador:** abra `https://seudominio.com.br/instalar.php` e preencha:
   - os dados do banco;
   - o endereço do site;
   - a sua conta de dono (e-mail e senha).
6. **Apague o `instalar.php`** pelo Gerenciador de Arquivos.
7. **Cron:** em "Trabalhos Cron", escolha "A cada 5 minutos" (`*/5 * * * *`) e use o comando:
   ```
   php /home/SEU_USUARIO/public_html/cron.php
   ```
   O caminho certo aparece no painel em **Sistema e backup**.
8. Entre no site, abra o **Painel** e:
   - coloque as chaves do Mercado Pago e do TMDB;
   - crie os grupos de fotos de perfil;
   - ajuste a aparência.

Depois de ligar o SSL, você pode forçar o `https` tirando o `#` das duas linhas no começo do arquivo `.htaccess`.

## Segurança (o que já está feito)

- Senhas com `password_hash` (bcrypt). Ninguém consegue ver a senha de ninguém.
- Todo formulário e todo pedido do JavaScript precisa do token CSRF.
- Freio contra força bruta no login, cadastro, esqueci a senha, PIN, códigos VIP, comentários e salas.
- Consultas preparadas (PDO) em todo lugar: sem SQL injection.
- Tudo que aparece na tela passa por `e()`: sem XSS.
- O `.env` e as pastas `app/` e `storage/` não abrem pelo navegador (`.htaccess`).
- A pasta `uploads/` não roda nenhum script, aceita só imagens (conferidas por dentro, não pelo nome) e no máximo 3 a 8 MB.
- As chaves do Mercado Pago, do TMDB e do SMTP ficam **criptografadas** no banco com a `APP_KEY` do `.env`.
- O pagamento é conferido direto na API do Mercado Pago (valor e moeda). O VIP é aplicado uma vez só, mesmo que o aviso chegue duas vezes.
- O "lembrar de mim" usa token trocado a cada uso. Trocar a senha desconecta os outros aparelhos.
- Cabeçalhos de segurança: nosniff, frame, referrer e permissions.

## Coisas para saber

- **Vídeos não ficam na hospedagem.** O catálogo vem da API (configurável em Aparência do site), e os players do painel são links do pCloud ou de outros servidores.
- **pCloud M3U8 passa pela hospedagem** e gasta o tráfego do plano. O MP4 do pCloud vai direto do pCloud para quem assiste. O repasse pode ser desligado em Aparência do site.
- **Salas:** hospedagem compartilhada não tem WebSocket. O site confere o estado da sala a cada ~1,5 s. Cada pedido é bem leve, mas com centenas de salas ao mesmo tempo vale um plano maior.
- **Backup:** use o botão em Sistema e backup (arquivo `.sql.gz`) ou o phpMyAdmin. A hospedagem não garante backup.
- **App Android, TV e iOS:** ainda falam com o Supabase. A próxima etapa é a API do app (`/api/app/...`) neste mesmo site, para tudo usar o MySQL.

## Pastas

```
index.php        entrada do site, do painel e da API
instalar.php     instalador (apague depois)
cron.php         tarefas automáticas
.env             configuração (criado pelo instalador — nunca compartilhe)
app/             código (src = classes, routes = páginas, views = telas, sql = banco)
assets/          css, js, imagens e hls.js
storage/         cache, sessões e logs (não abre pelo navegador)
uploads/         fotos e banners enviados
```
