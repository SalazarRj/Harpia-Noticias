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

## v0.16 — Nome do cliente e botão voltar

- **Admin → Aparelhos / Clientes:** mostra o nome em vez de "Celular Android". Ordem: apelido que você der no Admin (botão **Renomear**) → nome que o leitor informou no app → e-mail Pro → apelido no bolão → modelo do celular. Abaixo aparecem o modelo e a versão.
- **App cliente:** campo "Como podemos te chamar?" no Perfil e nas boas-vindas (opcional). O nome vai para o Admin e para a saudação do "Harpia em 5 minutos".
- **Voltar na tela Início:** o app vai para segundo plano em vez de fechar (reabre na hora). Se houver jogo sendo acompanhado ao vivo, pergunta se quer continuar recebendo o placar ou sair e parar.

## v0.17 — Voz natural

- **Vozes:** o Worker gera a narração com **Google Cloud Text-to-Speech (Chirp 3 HD, pt-BR)**; se não houver chave do Google, usa **Azure Neural**; sem nenhuma das duas, o app usa a voz do aparelho.
- **Como ativar (Google):** no Google Cloud, crie um projeto, ative a *Cloud Text-to-Speech API* (exige faturamento ativo, mas há cota grátis mensal), crie uma **chave de API** restrita a essa API e salve no GitHub como secret `GOOGLE_TTS_KEY`. O workflow envia para o Worker. Opcional: `GOOGLE_TTS_VOICE_FEMALE` / `GOOGLE_TTS_VOICE_MALE` (ex.: `pt-BR-Chirp3-HD-Zephyr`).
- **Economia:** cada trecho gerado fica 7 dias no D1 (`tts_cache`) e no celular (~60 MB). Manchetes e mercado do "Harpia em 5 minutos" são iguais para todos, então são gerados uma vez só. Teto mensal em `TTS_MONTHLY_LIMIT` (padrão 950 mil caracteres no Google, 480 mil no Azure); passou disso, o app volta para a voz do aparelho até virar o mês. Consumo em `/api/tts/status`.
- **App:** "Harpia em 5 minutos" e o leitor de matérias falam trecho por trecho (já baixando o próximo), sem o corte de 2.400 caracteres de antes; velocidade muda na hora; botão **"Baixar para ouvir offline"** no resumo diário (fica guardado o último resumo do dia).
- **Ativar pelo Admin (sem GitHub):** Admin → Sistema → Conexão & Update → **Voz natural**. Guia passo a passo com botões (Azure grátis F0 ou Google), campo para colar a chave (fica guardada no Worker, nunca volta inteira), botões "Ouvir feminina/masculina" para testar e "Remover chaves salvas". Chaves nos secrets do GitHub têm prioridade sobre as coladas no Admin.

## v0.17 — Convite VIP por link e tela nova do bolão

- **Admin → Pro → Assinantes:** opção **"Sem vencimento ∞"** (VIP ilimitado; pode suspender quando quiser), botão **Enviar convite** em cada assinante (e automático ao liberar acesso) e botão **Sem vencimento** para quem já existe. Corrigido: cadastrar assinante novo falhava (faltava gravar o canal).
- **Link do convite** `<worker>/convite/HRPA-...`: página que baixa o APK, copia o código e tem o botão **"Já instalei — ativar"**, que abre o app (`harpianoticias://vip?code=...`) e ativa sozinho. Se a pessoa só abrir o app, ele encontra o código copiado e pergunta se quer ativar. Não mostra o e-mail do assinante.
- **Bolão:** tela própria (não mais pop-up) para entrar e criar, com código grande, botão "Colar código", sugestões de nome e regras. Convite por link `<worker>/bolao/CODIGO`, que abre o app já com o código preenchido.

## v0.17 — Melhores momentos, lance a lance, jogos por data e idiomas

- **Tela do jogo:** depois do apito final aparece **Melhores momentos**, que abre o YouTube (app ou navegador) com a busca pronta: placar + times + campeonato/fase + ano e filtro de data de envio, para não confundir com outro confronto entre os mesmos times. **Lance a lance** em texto (vem do ESPN, no idioma que ele mandar), atualizando junto com o placar.
- **Esportes:** seletor **Ontem · Hoje · Amanhã · 📅 Outro dia** nos jogos. Worker: `/api/sports/matches?date=AAAAMMDD` (cache de 6 h para dias que já passaram).
- **Resumo da noite:** de manhã (7h–13h), uma notificação por dia com o placar dos jogos de ontem do seu time; ao tocar, abre o jogo.
- **Idiomas:** Perfil → Idioma: **Idioma do celular**, Português, English, Español, 日本語. Toda a interface passa por `tl()` (dicionário em `UiDictionary.kt`); notícias e textos gerados no servidor seguem no idioma da fonte (no japonês, o conteúdo vem em inglês).
- **Radar de tempestade corrigido:** a RainViewer limitou a API grátis em 2026 (só passado, zoom máx. 7, sem satélite/previsão). Agora o radar usa zoom nativo 7 ampliado pelo mapa, vem pelo Worker (`/api/radar`, cache 2 min) com crédito "Radar: RainViewer.com" na tela; a aba Satélite usa nuvens infravermelhas da **NASA GIBS** (GOES/Himawari, grátis, sem chave); o mapa de fundo troca sozinho para OpenStreetMap/Esri se o CARTO falhar.

## v0.18 — Aba Salvas e modal de saída

- **Notícias salvas (aba própria):** nova aba **Salvas** na barra de baixo, com contador das que faltam ler. Abas **Para ler · Lidas · Todas**, barra de progresso, busca (a partir de 6 salvas), selo **Offline** quando o texto está guardado. Em cada card: **Marcar lida** e **Remover**, com **Desfazer**; arrastar para a esquerda remove, para a direita marca como lida. Botão **Limpar lidas**. No fim de uma notícia salva aparece **"Terminou de ler? Remover das salvas"**. No Início, faixa **"Para ler depois"**; no Perfil, atalho. Ao salvar, aviso "Salva! Veja na aba Salvas". "Excluir dados da conta" agora apaga também as salvas.
- **Voltar na tela Início:** em vez de sumir direto para o segundo plano, abre um modal com **Rodar em segundo plano**, **Encerrar** e **Cancelar** (e **Encerrar e parar os jogos ao vivo** quando há jogo sendo acompanhado). Em qualquer opção as notificações continuam chegando.
- **Tela do jogo em abas:** barra de abas em pílula (fica fixa no topo ao rolar) com **Resumo** (melhores momentos, gols e cartões, últimos 3 lances), **Lance a lance** (lista completa, filtro "Só gols", gols destacados em verde, bolinha vermelha quando ao vivo), **Estatísticas** (com escudos dos times) e **Tabela** (classificação + outras tabelas). Jogo ao vivo abre direto em Lance a lance; os demais, em Resumo.
- **Harpia em 5 minutos pelos seus assuntos:** o app manda os assuntos marcados (`topics=Tecnologia|Esportes|...`) e o Worker monta as manchetes só desses temas, agrupadas ("Em Tecnologia…"), até 6 notícias. Mercado só entra se Economia/Mercados/Finanças estiver marcado; times, se Futebol/Esportes estiver. Tudo marcado = resumo geral, como antes. Na tela do áudio há o cartão **Seus assuntos** (os mesmos dos alertas da redação) e o botão **Atualizar resumo**.
- **Enviar no WhatsApp:** botão verde na tela do áudio. Abre o WhatsApp (ou o Business; sem ele, o menu de compartilhar) com o texto pronto: clima, manchetes com link, mercado, times e o link `<worker>/baixar` (página nova para baixar o app).
- **Radar refeito, nativo:** saiu o WebView/Leaflet (o mapa ficava todo preto). Agora o mapa é montado no próprio app com tiles: fundo CARTO escuro + nomes por cima, **chuva** da RainViewer (via `/api/radar`, legenda Fraca→Forte) e **satélite** infravermelho da NOAA/NESDIS GOES-East (grátis, sem chave, Américas), animação das últimas ~2 h, arrastar para mover, botões +/−/centralizar e toque nos pontinhos para ir a um horário.
