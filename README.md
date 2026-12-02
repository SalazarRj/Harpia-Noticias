# Harpia Notícias — v0.2

Dois apps Android (Kotlin + Jetpack Compose) e um Worker na Cloudflare:

| Pasta | O que é |
|---|---|
| `app/` | **App cliente** (tema claro): Início (clima, faixa de cotações, destaques em carrossel), Notícias e Esportes (chips por categoria, busca, salvar), Esportes e Finanças (Ibovespa/Dólar/BTC/Euro com gráfico, Maiores Altas, notícias de mercado). Perfil com salvos, tópicos de notificação e URL do servidor. |
| `admin/` | **App admin** (tema escuro): Painel Geral (saúde do Cron RSS, Finanças e Clima, cache, Forçar Atualização), Fontes RSS (buscar, filtrar, ligar/desligar, Nova Fonte com teste do feed) e Curadoria e Push (fixar no topo, disparar notificação por tópico). |
| `worker/` | **Cloudflare Worker + D1**: a cada 10 min lê os RSS, cotações (AwesomeAPI + brapi.dev) e clima (Open-Meteo). Cria as tabelas sozinho e já vem com fontes do G1, ge, InfoMoney e O Globo. |

## Colocar no ar (só pelo GitHub)

1. Suba esta pasta para um repositório no GitHub.
2. Em **Settings → Secrets and variables → Actions → Secrets**, crie:
   - `CLOUDFLARE_API_TOKEN` — token com permissão *Workers Scripts: Edit* e *D1: Edit*
   - `CLOUDFLARE_ACCOUNT_ID`
   - `ADMIN_KEY` — uma senha qualquer; é ela que você digita no app admin
   - `BRAPI_TOKEN` *(opcional)* — libera mais ações em "Maiores Altas"
3. Rode o workflow **Deploy Worker + Build APKs** (ou faça um push). Ele cria o banco D1, publica o Worker, embute a URL nos apps e gera a release `v0.2` com os dois APKs.
4. No app admin, toque no avatar → informe a URL do Worker (aparece no resumo do workflow) e a `ADMIN_KEY`.

Opcional: a variável de repositório `WORKER_URL` fixa a URL embutida nos apps (útil se usar domínio próprio).

## Versões

Ficam em `gradle.properties` (`APP_VERSION_CODE/NAME` e `ADMIN_VERSION_CODE/NAME`). Suba +1 a cada entrega para o Android aceitar a atualização por cima.

## Assinatura

O keystore `keystore/harpia-noticias.jks` vem junto para os APKs saírem sempre com a mesma assinatura (senão a atualização falha). **Se o repositório for público**, apague o arquivo do repositório e use os secrets `KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` e `SIGNING_KEY_PASSWORD`.

## Notificações

O admin grava o push no Worker; o app cliente consulta a cada ~15 min (WorkManager) e mostra só os tópicos que o leitor escolheu no Perfil. Não precisa de Firebase. Se quiser entrega instantânea depois, dá para trocar por FCM.

## Leitor interno e Auto-Update (v0.3+)

- **Leitor interno:** Ao tocar em uma notícia no app cliente, a matéria abre dentro do próprio aplicativo (Modo Leitor limpo via `/api/article`, com botão para alternar para WebView interna caso haja paywall).
- **Release pelo Worker / Auto-Update:** Ao final de cada build no GitHub Actions, o workflow registra as versões em `/admin/release` no Worker. Tanto o app cliente quanto o app admin verificam `/api/update` ao abrir e baixam via `/api/download/app` e `/api/download/admin`.
  - **Se o repositório for privado:** configure a variável `R2_BUCKET` (com binding `RELEASES_BUCKET` no `wrangler.toml`) **ou** o secret `GH_RELEASE_TOKEN` (PAT com permissão *Contents: Read*) para o Worker servir os APKs diretamente.

## Placar ao vivo turbo (v0.12)

- **Worker:** cada campeonato tem cache próprio do scoreboard do ESPN — **15 s** quando há jogo rolando ou começando, 3 min quando não há. O status agora respeita `completed`/`STATUS_FULL_TIME` (vira "Encerrado" na hora), traduz "Intervalo", "Adiado", "Encerrado (pênaltis)" etc., e um jogo que o ESPN deixar "travado" como ao vivo por mais de 4 h é tratado como encerrado.
- **Tela do jogo:** `/api/sports/match` devolve placar, status e lances junto com as estatísticas (os lances vêm do scoreboard, que o ESPN atualiza antes do summary). O app busca de novo a cada ~15 s enquanto o jogo está rolando, para sozinho quando acaba ou quando o app vai para segundo plano, e tem botão de atualizar no topo.
- **Início e Esportes:** os cards de jogos se atualizam sozinhos (~20 s com jogo ao vivo, ~2 min sem).
- "Limpar cache" no admin também apaga o cache de placares.

## Atualização do Admin em qualquer canal (v0.13)

- O app **Admin** agora sempre recebe a versão mais nova publicada, seja Alpha, Beta ou Lançamento. A regra está no Worker (`/api/update?target=admin`), então até um Admin antigo, preso no canal Lançamento, passa a enxergar o build novo assim que o Worker for publicado.
- O app **cliente** continua respeitando o canal de cada aparelho/assinante (Lançamento → só estável; Beta → beta+estável; Alpha → todos).

## Tabelas do futebol (v0.14)

- **Esportes → "Tabelas do futebol":** escolha o **país** (Brasil, Inglaterra, Espanha, Itália, Alemanha, França, Portugal, Holanda, Argentina, EUA, Arábia Saudita, Europa, América do Sul) e aparecem os **campeonatos** dele (ex.: Brasil → Série A e Série B; Europa → Champions, Liga Europa, Conference).
- **Tabela completa:** posição, clube, P, J, V, E, D e SG, com a faixa colorida de cada zona; seus times favoritos ficam destacados.
- **Zonas de classificação:** legenda com as cores e posições que o ESPN informa (Champions, Liga Europa, Libertadores, Sul-Americana, acesso, rebaixamento...), traduzidas para português.
- **Regras da competição:** formato (ex.: 20 clubes, turno e returno, 38 rodadas), pontuação e critérios de desempate em ordem.
- **Tela do jogo:** no fim aparece a classificação do campeonato com os dois times da partida destacados, e um botão para abrir as tabelas de outros países.
- Worker: `/api/sports/standings?league=<slug>` aceita todos os campeonatos do catálogo e devolve `zones`, `rules` e `catalog`; nova rota `/api/sports/catalog`.

## v0.15 — Meu time, ao vivo, bolão e mais

- **Acompanhar ao vivo:** botão na tela do jogo, no "Meu time" e na notificação "Bola rolando". Abre uma notificação fixa com o placar atualizado a cada ~20 s, avisa GOL na hora (com o autor) e o fim do jogo. Serviço em primeiro plano (`LiveMatchService`, tipo `dataSync`), sem Firebase.
- **Meu time:** contagem regressiva para o próximo jogo, onde assistir, "Adicionar à agenda", jogo ao vivo, próximos jogos, últimos resultados (V/E/D), posição e trecho da tabela e notícias do clube. Cartão na Início e em Esportes. Worker: `/api/sports/team?name=`.
- **Widget "Harpia · Meu time":** placar ao vivo ou próximo jogo do seu time na tela inicial.
- **Em várias fontes:** o Worker agrupa a mesma notícia de veículos diferentes e (com Workers AI) gera resumo e "por que importa". Worker: `/api/stories`; os resumos são gerados no cron. Binding `[ai]` no `wrangler.toml`; sem ele, usa o trecho da matéria mais completa.
- **Harpia em 5 minutos:** resumo narrado com clima, manchetes, mercado e seus times. Worker: `/api/daily-audio`.
- **Compartilhar como imagem:** placar (com escudos e gols) e notícias viram um card 1080×1350 com a marca Harpia.
- **Boas-vindas:** na primeira abertura, escolhe assuntos, time e libera localização/notificações.
- **Bolão entre amigos:** criar, convidar por código, palpitar até o apito inicial e ranking (placar exato 10, vencedor/empate 5). Só pontos, sem dinheiro. Worker: `/api/pools...` + tabelas D1 `pools`, `pool_members`, `pool_predictions`, `match_results` (criadas sozinhas).
- **Limites do plano grátis** (editáveis no Admin → Pro): jogos ao vivo simultâneos (1), bolões (2), blocos do áudio (4).
