# Better Anime — V48

Projeto Android Kotlin / Jetpack Compose. A interface mantém as seções principais e utiliza os dados de catálogo obtidos da fonte configurada, sem preencher as telas com obras inventadas.

- Home: destaques, lançamentos e populares a partir de metadados ao vivo, com cache local de resultados obtidos a partir desta versão.
- Lista, temporada e pesquisa: trabalham com as obras recuperadas pelo catálogo disponível; não equivalem à busca integral do site.
- Calendário: programação ao vivo, cache local e abertura no dia da semana atual. A lista de rotas revisadas embutida serve para validar e correlacionar metadados; não preenche a programação.
- Detalhes: metadados e episódios disponíveis na fonte, sem valores fabricados. Campos sem informação aparecem indisponíveis.
- Favoritos, completos, episódios marcados e histórico: dados locais, sem preenchimento inicial. As marcações de obras reais conhecidas da versão anterior são migradas quando existentes.
- Entrada e conta: conta local com usuário e senha (V32), guardada só neste aparelho; sem autenticação externa simulada.
- Reprodução: mídia HTTPS autorizada configurada em `app/src/main/res/raw/authorized_media.json` ou retornada pela API HTTPS do titular dos direitos. A configuração entregue não contém URLs. Sem fonte, a tela de episódio abre com a área de vídeo preta e informa que a mídia está indisponível. O player não inicia nem registra reprodução sem mídia real. Os controles de reprodução são desativados enquanto não há mídia. Transmissão e salto de introdução ficam inativos até haver integração e marcadores reais.
- Nenhum vídeo de teste, pôster fictício, obra de reserva ou histórico pré-preenchido.

## Compilar
Abra a pasta BetterAnime no Android Studio e sincronize com Gradle. Requer JDK 17, Android SDK 34 e acesso aos repositórios de dependências. Em uma instalação com Gradle 8.7 disponível, execute `gradle assembleDebug`. O projeto não inclui o executável do Gradle Wrapper.
Validação estática: `python3 tools/check_project.py` (não substitui compilação nem teste em dispositivo).

## V25 — Restauração visual
Home sem barra de status nem botão de atualização adicional, carrossel com proporção de referência, indicação de progresso original e menu de lançamentos. Tela de episódio com player 16:9, controles sobre o vídeo, tela cheia, área de comentários e lista dos episódios reais. Sem vídeos ou comentários inventados.


## V26 — integração de mídia
O player Media3 força o MIME de HLS para a fonte marcada como `hls`, inclusive quando a URL não termina em .m3u8. Os idiomas são selecionados de acordo com os dados reais do episódio. A seleção exige uma fonte válida e uma obra já verificada pelo catálogo.

### Configuração pelo titular dos direitos
Em `app/src/main/res/raw/authorized_media.json`, preencha:
- `authorizedHosts`: lista de domínios HTTPS de mídia autorizados.
- `endpoint`: URL HTTPS da API oficial de reprodução, fornecida pelo titular; deixe vazio para usar apenas as fontes locais.
- `sources`: fontes fixas opcionais. Cada item contém `catalogPath`, `season` (padrão 1), `episode`, `language` (Dublado, Legendado ou Original), `kind` (hls ou mp4) e `url` (HTTPS).

O app chama a API com os parâmetros GET `catalogPath`, `season` e `episode`. A resposta deve ser JSON com a propriedade `sources`, seguindo a mesma estrutura de itens. Forneça URLs de reprodução renovadas pelo servidor, não URLs blob temporárias. Nenhuma URL de mídia foi incluída neste pacote. O layout original foi preservado.

A verificação estática foi executada; a compilação e a reprodução não foram testadas neste ambiente sem Gradle/Android SDK.


## V27 — Home e idiomas
A Home oculta completamente as seções Continue assistindo e Favoritos quando não há itens. Elas reaparecem automaticamente ao registrar progresso de reprodução ou favoritar uma obra e desaparecem ao remover o último item. A ordem e o visual dos demais blocos permanecem iguais.

O diálogo de idioma usa apenas os rótulos informados pelo episódio (Legendado, Dublado ou Original); quando o serviço autorizado retorna fontes, seus idiomas prevalecem. Se houver uma opção, somente seu botão é mostrado e ela é selecionada automaticamente; se houver duas, ambas são exibidas.


## V28 — Imagem de episódio nos lançamentos
Cada card solicita a arte de `app-episode-card img[appimagefallback="episode"]` na página de detalhes, correlacionada pelo título, temporada e número de episódio. A miniatura da obra não é usada como substituta. Se a imagem específica não existir ou não puder ser verificada, o card informa indisponibilidade. A consulta é assíncrona, limitada a duas páginas em paralelo, e as referências de imagem são armazenadas em cache por temporada. O seletor de temporada, quando necessário, é consultado somente na página de detalhes. O carrossel e todas as demais telas permanecem com as dimensões originais.


## V29 — Seletor de temporada
O menu de temporadas é carregado a partir das opções reais da página de detalhes. A extração usa o elemento app-dropdown, o seu atributo aria-controls e os botões dentro do menu associado. O botão aparece junto aos controles de ordenação, mantendo o restante da tela. A lista de episódios, a busca, as marcações assistidas, o histórico e a busca de mídia usam a temporada selecionada; registros antigos permanecem associados à temporada 1. As fontes de mídia de outra temporada não são reutilizadas. A consulta de miniatura dos lançamentos usa o seletor verificado na página.


## V30 — Carregamento skeleton na Home
Os espaços de imagens exibem um bloco cinza-escuro com pulsação discreta enquanto os dados ou a imagem são carregados. Vale para o banner, lançamentos, populares, favoritos e Continue assistindo quando houver itens. A animação termina automaticamente quando a imagem é carregada ou a consulta termina. As dimensões dos cards, títulos, botões e demais telas não foram modificadas. Não há obras ou imagens de demonstração.

## V31 — Carregamento mais rápido
- Ao abrir o app (durante a abertura/entrada) o catálogo em cache já é lido e suas imagens são decodificadas em segundo plano, e a atualização do site começa ali mesmo. Home, Lista e abertura compartilham uma única leitura em andamento em vez de abrir uma WebView para cada uma.
- Imagens: pedidos da mesma URL compartilham um único download; até 6 em paralelo (antes 4); cache em memória proporcional à RAM do aparelho (antes fixo em 24 MB); os bytes originais vão direto para o disco, sem recomprimir o JPEG e sem listar a pasta a cada imagem; a conexão HTTPS é reaproveitada entre downloads.
- WebView de metadados: verifica a página a cada 150 ms (antes 400 ms), com o mesmo tempo máximo, e não baixa fontes.
- Miniaturas de episódio: acerto no cache retorna na hora, sem esperar vaga nem abrir WebView, e não expira (a arte de um episódio publicado não muda); páginas em paralelo passaram de 2 para 3.
- Dimensões, textos e demais telas permanecem iguais. Não compilado neste ambiente: compile e teste em dispositivo.

## V32 — Boas-vindas, login e registro
Três telas conforme os prints: boas-vindas (logo, \"Junte-se a nós!\", botão Iniciar sessão), login (Nome de Usuário, Senha com mostrar/ocultar, Esqueci minha senha..., Iniciar sessão, Google, Discord, Registrar) e registro (Nome de Usuário, Senha, Confirmar Senha, setas voltar/avançar). Com o teclado aberto o cabeçalho encolhe e o painel branco sobe, como nos prints; o botão voltar do sistema retorna uma etapa.
- A conta é local: o registro guarda o usuário e a senha como hash PBKDF2 (com sal) nas preferências do app; o login confere esse hash. Não há servidor.
- Os ícones Google e Discord e o link Esqueci minha senha são apenas visuais: mostram um aviso e não fazem integração nem autenticação simulada.
- Quem já estava com a sessão aberta continua entrando direto.
- Não compilado neste ambiente: compile e teste em dispositivo.


## V33 — Seletor de qualidade do vídeo
A engrenagem dos controles do player abre o menu Qualidade. O player Media3 detecta as faixas de vídeo suportadas e lista somente as resoluções realmente disponíveis. Auto usa a seleção adaptativa normal, informando a resolução atual quando conhecida. Uma resolução fixa aplica um override exclusivamente à faixa de vídeo, sem reiniciar o episódio, alterar idioma ou posição. A opção permanece desativada até uma mídia autorizada ser preparada. O login e as demais melhorias da V32 são mantidos.


## V34 — API Home
A consulta GET a `https://api.animefire.one/home?v=3` é priorizada. A estrutura foi validada com o JSON fornecido: `data.hero.items`, `data.carousels` (chaves `new-episodes` e `most-liked`), títulos BR/JP, imagens, temporada, episódio, idioma e ID de episódio. Os mesmos filtros de catálogo e imagens das versões anteriores continuam ativos. O endereço do anime é construído apenas com o ID de anime, não com o ID de episódio. Os três blocos preservam o cache existente e, caso a API não responda ou algum bloco esteja ausente, há consulta alternativa aos metadados da página para esse bloco. A resposta fornecida é usada para validar a estrutura, não distribuída como dados fixos. As demais APIs aguardam exemplos de resposta. Nenhum endereço de reprodução foi incluído; o player continua usando fontes autorizadas configuradas.


## V35 — API de detalhes da obra
A consulta de metadados `/anime/{id}?v=3` alimenta detalhes, temporadas, episódios, idiomas, IDs e imagens `still_src`. O transporte HTTPS é compartilhado com a Home, com limite de tamanho, timeout e sem credenciais. Os resultados são verificados pelo ID da obra, título e classificação, e separados por temporada no cache existente. A imagem de episódio é reutilizada nos lançamentos, sem abrir outra página quando já disponível. Caso a API não responda ou não tenha uma temporada específica, os metadados da página continuam como alternativa. A estrutura foi conferida com a resposta de Overgeared fornecida. A API de episódio individual e a contagem de comentários aguardam exemplos de resposta. O layout permanece intacto.


## V36 — API de episódios (reprodução autorizada)
A API `/episode/{id}?v=3` fornece dinamicamente os streams do episódio, sem gravar URLs temporárias no APK. O ID da obra, ID do episódio, temporada, número e classificação já verificada são requisitos para aceitar a resposta. Apenas streams HTTPS online dos domínios explicitamente autorizados em `authorized_media.json` são aceitos; o exemplo fornecido usa o domínio akumast.net. A opção `useEpisodeApi` ativa esse serviço quando existe autorização para utilizar as fontes. Para desativá-lo, defina false. O MIME HLS é informado explicitamente ao Media3 mesmo quando a extensão da URL é diferente de .m3u8. Os idiomas disponíveis são filtrados pela disponibilidade, e as resoluções reais continuam sendo determinadas pelo Media3. Os dados de stream são reutilizados em memória por até 15 segundos para compartilhar a abertura do seletor e do player, sem persistir as URLs. Não há tentativa de contornar bloqueios, autenticação ou DRM. O parser também reconhece os metadados de próximo episódio. A contagem de comentários aguarda exemplo de resposta. A reprodução exige que API e servidor estejam acessíveis e que o responsável tenha autorização de uso.


## V37 — Correções do player e estrutura da programação
O player separa consulta de mídia, bufferização, reprodução e erro. A opção Tentar novamente solicita uma nova resposta ao serviço autorizado, sem reutilizar um endereço expirado, preserva a posição registrada e não contorna restrições do servidor. O erro exibe apenas o código do Media3, não a URL. A mídia continua com verificação de obra, temporada e classificação. O parser da programação aceita o JSON fornecido (`data.animes[].next_air.date`) e converte a data para o dia da semana, respeitando as rotas revisadas. A URL de programação ainda não foi enviada: `schedule_api_endpoint` em `res/values/catalog_api.xml` permanece vazio; o calendário mantém o carregamento anterior. O arquivo de resposta não foi embutido no aplicativo.


## V38 — Pesquisa
- Pesquisa local imediata no catálogo revisado, sem esperar a atualização da Home.
- Leitor do JSON de pesquisa com títulos, capas reduzidas, idiomas, ano e paginação.
- O endpoint conhecido é /animes/pesquisar; o parâmetro do termo não foi fornecido na resposta. Defina search_api_query_parameter em catalog_api.xml após confirmar o Request URL real. Até lá a pesquisa local continua funcionando.
- Resultados remotos limitados às rotas revisadas, pois a listagem não informa classificação etária.
- O layout original foi mantido; resultados remotos só atualizam a lista após pausa de digitação.

## V39 — Capas dos lançamentos
- Usa o still explícito da Home quando disponível. Nunca usa poster_src como miniatura do episódio.
- Quando a Home não fornece still, consulta os detalhes da obra e o still_src do episódio/temporada. Se necessário, utiliza o HTML do app-episode-card e apenas img[appimagefallback="episode"].
- Uma única consulta de detalhes por obra/temporada, com cache e validação do número e ID quando disponível; a leitura HTML aguarda a imagem específica em vez de aceitar cards sem imagem.
- Layout e dimensões dos lançamentos mantidos.

## V40 — Resolução e diagnóstico do player
- Atualiza detalhes quando o ID do episódio diverge do catálogo em cache ou quando faltam dados.
- Uma tentativa manual renova os detalhes e a consulta do episódio, preservando a verificação de identidade, classificação e fonte autorizada.
- Informa separadamente erro de catálogo, episódio ausente/divergente, resposta da API indisponível, fonte offline, idioma indisponível e erro do player.
- Não presume que is_offline=false garante reprodução. URLs não são salvas no projeto.

## V41 — Pesquisa pela API
- Configura o parâmetro q da rota /animes/pesquisar e habilita a solicitação remota.
- Busca em títulos BR, JP e US, sem diferenças de maiúsculas ou acentos.
- Confere classificação e identidade de obras fora do catálogo revisado, antes de mostrar resultados. Mantém a regra de classificação até 14.
- Validação concorrente limitada, cache de classificação, paginação e mensagens de erro separadas de uma busca vazia. Layout preservado.
- Parâmetro baseado na documentação independente da API; conexão ao vivo e compilação Android ainda não verificadas.

## V42 — Revisão das integrações
| Integração | Estado no código |
| --- | --- |
| Home, populares e lançamentos | API ativa, com alternativa de metadados |
| Detalhes, temporadas, miniaturas | API ativa, com alternativa HTML |
| Pesquisa | API ativa, parâmetro q |
| Episódios, idiomas e player autorizado | API ativa, resolução existente |
| Calendário | API candidata ativada; somente aceita o JSON esperado; tenta rota pública observada na página e mantém alternativa HTML/cache |
| Contagem de comentários | GET ativado ao abrir a seção; mostra somente o total confirmado |
| Track | Não envia evento de rastreamento |
| Google/Discord, login remoto | Sem credenciais/endpoint oficial; conta local mantida |
| Endpoint independente de mídia | Não configurado, pois a API de episódio já está ativa |
As rotas conhecidas foram revisadas; não houve teste de conexão ao vivo/compilação Android. A rota de calendário é candidata até confirmar resposta. Não são enviados dados de login ou rastreamento.


## V43 — API do calendário confirmada
- GET https://api.animefire.one/animes/lancamentos?v=3 confirmado pelo cabeçalho :path fornecido em 08/12/2026.
- Usa a rota definitiva sem descoberta adicional, mantendo validação do JSON, cache e alternativa de metadados.
- Mantém a interface original (título e rota, sem imagens no calendário).
- Não houve teste ao vivo no Android.

## V44 — Home e pesquisa
- A Home atualiza a cada dois minutos enquanto visível e amplia lançamentos com rotas revisadas do catálogo/calendário e novas obras encontradas nos carrosséis, somente após validação da classificação.
- Imagem de episódio continua independente da capa da obra; tenta novamente quando a Home atualiza. Quando falta a miniatura nos detalhes, também lê nextEpisode.still_src da resposta do episódio anterior, somente se a identidade e temporada coincidirem.
- Pesquisa consulta a versão 3, com compatibilidade com a rota padrão quando a resposta indicar erro de versão/formato.
- Erros HTTP, rede, TLS, timeout e formato ficam visíveis. Não tenta contornar HTTP 401/403/429.
- Transporte com prazo maior de conexão e leitura e aceitação de JSON em tipos de conteúdo compatíveis. Nenhuma regra de classificação foi removida.
- Teste de conexão ao vivo ainda necessário.

## V45 — Tela cheia do player
- Rota do player fora do ModalNavigationDrawer; nenhuma tela anterior ou menu é desenhado atrás do vídeo.
- PlayerView usa TextureView com tamanho do contêiner, ajuste fit e fundo preto; controles próprios mantidos.
- Orientação e barras de sistema restauradas ao sair, não a cada rotação.
- Instância do ExoPlayer não depende da orientação; mantém episódio, posição e qualidade.
- Necessário testar a rotação em dispositivo Android, especialmente Android 14+.

## V46 — Diagnóstico da mídia
- Mantém correção de tela cheia da V45.
- Distingue HTTP da API de metadados do HTTP da mídia, mostra o código retornado pelo servidor e idade do cache quando disponível, sem gravar/exibir URLs de mídia.
- Usa formato HLS/MP4 informado explicitamente pelo serviço e mantém compatibilidade existente quando não há indicação; rejeita formatos explícitos não suportados.
- Não contorna restrições de acesso nem garante reprodução quando a API responde 200.
- Teste de reprodução no Android necessário.

## V47 — Auditoria das APIs e detalhes

| Área | Problema encontrado no código | Tratamento |
| --- | --- | --- |
| Detalhes | A falta de episódios/temporadas fazia a obra inteira desaparecer | Metadados e lista de episódios independentes; temporadas presentes derivadas da resposta; nenhum episódio inventado |
| Identidade | Comparação de títulos demasiado rígida | Normalização de espaços/Unicode, títulos alternativos e ID exato |
| Classificação | Dados antigos podiam sobreviver a uma restrição confirmada | Invalidação de cache para restrição/identidade divergente, mantendo o limite etário anterior |
| Erros de detalhes | Uma única mensagem escondia a causa | Indica erro HTTP, rede, formato, classificação, ausência de dados; botão para atualizar |
| Transporte | Muitas consultas simultâneas e nenhuma pausa para 429 | Limite global de 4, pausa de Retry-After, verificação JSON sem aceitar HTML |
| Home | Lista explicitamente vazia podia deixar lançamentos antigos | Aceita uma lista vazia confirmada da API; não confunde ausência de dados com feed vazio |
| Calendário | Alternativa HTML/cache validava somente o título | Confere título e rota juntos |
| Pesquisa | Resultado inválido com título nulo | Descarta títulos ausentes; mantém configuração e diagnóstico HTTP |
| Player e imagens | Dependem dos dados verificados de obra/episódio e de serviços externos | Mantém validações, tela cheia e diagnóstico da V46. Não altera URLs ou restrições de mídia |

A lista de episódios pode estar legitimamente vazia. Dados de rede e status HTTP 200 informados pelo usuário não demonstram que a reprodução funciona. Não foram feitas alterações de credenciais, cookies, proteção de acesso ou TLS. A compilação e a conexão real no Android não foram verificadas.

## V48 — Capas do catálogo
- Preserva poster_src dos itens revisados do calendário para uso em cartões; o calendário continua mostrando apenas títulos.
- Mescla referências por rota priorizando capas válidas, sem usar o banner horizontal como pôster.
- Cartões da lista, temporada, favoritos e pesquisa resolvem capas ausentes pelos detalhes da obra, mantendo a validação de identidade e classificação.
- Usa cache existente de imagens e skeleton durante carregamento. Não troca a miniatura do episódio pela capa da obra.
- Sem teste de compilação ou rede ao vivo no Android.

## V49 — Capas com variantes da pesquisa
- A amostra JSON recebida possui `data` como lista paginada, `titles`, `poster_src`, `poster_srcset`, `audio` e `published_at`. Os resultados continuam sujeitos à validação de identidade e classificação; a amostra por si só não informa a classificação.
- Parser compartilhado para capas de pesquisa, Home, calendário e detalhes, usando tamanhos TMDB da mesma imagem.
- Recuperação de capa em w500, w342, w185 e original, com alternativas de metadados da mesma obra. Mantém em cache a variante que funcionou.
- Pesquisa preserva metadados remotos e pode aproveitar a capa local da mesma identidade. Não altera o endpoint de pesquisa: a amostra não revela o parâmetro da consulta.
- Sem alteração do layout, das permissões ou do player. Verificação estática; compilação e rede real ainda precisam ser testadas.

## V50 — Listas completas e filmes paginados
- Integra os dois endpoints comprovados pelos JSONs: /animes?page=N e /animes/filmes?page=N.
- A amostra de animes informa 3.494 registros e 117 páginas; a de filmes, 481 registros e 17 páginas. Os totais pertencem ao servidor, não equivalem a obras já verificadas no app.
- Lista de Animes utiliza dados da API, mantendo a lista local revisada como alternativa. O menu Filmes usa o mesmo estilo de cartões e filtro local.
- Botão Carregar mais solicita somente a página seguinte; a falha de uma página preserva as anteriores e permite nova tentativa. Os filtros por letra e gênero atuam sobre os itens já carregados (gênero depende de detalhes salvos).
- Quando o título BR estiver ausente, usa US ou JP. Identidade exata e classificação permanecem verificadas; nenhuma obra não verificada é exibida.
- Capas reais com poster_srcset, skeleton e cache V49. Nenhum catálogo fictício incluído.
- Verificação estática do projeto; sem compilação ou teste de rede Android.

## V51 — Pesquisa com requisição confirmada
- GET de primeira página idêntico ao observado em Network: /animes/pesquisar?q=TERMO&v=3, sem page=1.
- Espaços codificados com + e caracteres especiais codificados por URLEncoder; próximas páginas usam &page=N.
- Confere meta.path da pesquisa, página solicitada e correspondência dos títulos BR/JP/US.
- Distingue falha de transporte, JSON inesperado, resultado não correspondente, classificação fora do catálogo e verificação ainda indisponível.
- Nova tentativa substitui a página correspondente em vez de duplicar entradas; as demais páginas permanecem.
- Mantém filtro de classificação e identidade, sem cookies, credenciais ou mudanças de segurança. A URL foi confirmada pelo usuário com HTTP 200 no navegador; isso não prova funcionamento no Android.
- Verificações estáticas concluídas. Compilação e teste em dispositivo não realizados.

## V52 — Painel Supabase (BetterAnime Painel)
- Login e registro por email e senha no Supabase do painel (`Cloud.kt`); a conta local antiga foi substituída.
- VIP: a validade definida no painel remove os anúncios; aviso automático quando a conta vira VIP.
- Notificações do painel aparecem em diálogo (verificação a cada 1 minuto).
- Unity Ads: Game ID e Ad Unit vêm do painel; intersticial ao abrir episódio, no máximo a cada 4 minutos.
- Atualização: se o `versionCode` do painel for maior que o do app, mostra aviso; se marcada como obrigatória, bloqueia o app até baixar o APK.
- versionCode 52. Dependência nova: `com.unity3d.ads:unity-ads:4.12.5`.


## Nova versão — pCloud e lançamentos do painel
- Players do pCloud (painel > Obras, tipo "pCloud"): o app pede ao pCloud o endereço do MP4 na hora do play, pelo próprio celular e sem Referer (o endereço só vale para o aparelho que pediu). Se o link falhar ou o tráfego do mês acabar, fica o player da API do mesmo idioma.
- Episódios cadastrados no painel aparecem em "Lançamentos" na Home, pela data do cadastro: um card por episódio (dublado + legendado juntos), até 4 por obra e 24 no total, dos últimos 30 dias. Episódio que a API já mostra não repete.
- Players de parceiros (tipo "partner") são ignorados pelo app.
