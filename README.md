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
