// Harpia Notícias — Worker (Cloudflare Workers + D1)
// Rotas públicas: /api/home, /api/news, /api/finance, /api/weather, /api/push, /api/categories
// Rotas admin (header X-Admin-Key): /admin/status, /admin/refresh, /admin/sources, /admin/articles, /admin/push

import { parseFeed } from "./rss.js";

const VERSION = "0.53";
const CATEGORIES = ["Brasil", "Economia", "Mercados", "Futebol", "F1", "Esportes", "Mundo", "Tecnologia", "Novelas & TV", "Cinema", "Entretenimento", "Games", "Ciência & Saúde", "Carros", "Música", "Astronomia", "Viagens", "Gastronomia", "Agro", "Carreira", "Geral"];
const SPORT_CATEGORIES = ["Futebol", "F1", "Esportes"];
const FINANCE_CATEGORIES = ["Economia", "Mercados"];
const PUSH_TOPICS = ["Geral", ...CATEGORIES.filter((c) => c !== "Geral"), "Finanças"];

const DEFAULT_SOURCES = [
  ["G1 - Brasil", "https://g1.globo.com/rss/g1/politica/", "Brasil", 1],
  ["G1 - Economia", "https://g1.globo.com/rss/g1/economia/", "Economia", 1],
  ["Globo Esporte", "https://ge.globo.com/rss/ge/futebol/", "Futebol", 1],
  ["ge - Fórmula 1", "https://ge.globo.com/rss/ge/motor/formula-1/", "F1", 1],
  ["InfoMoney", "https://www.infomoney.com.br/feed/", "Mercados", 1],
  ["G1 - Mundo", "https://g1.globo.com/rss/g1/mundo/", "Mundo", 1],
  ["G1 - Tecnologia", "https://g1.globo.com/rss/g1/tecnologia/", "Tecnologia", 1],
  ["O Globo", "https://oglobo.globo.com/rss/oglobo", "Geral", 0],
];

const STOCKS = ["PETR4", "VALE3", "ITUB4", "MGLU3", "BBDC4", "BBAS3", "WEGE3", "ABEV3"];
const FREE_STOCKS = ["PETR4", "VALE3", "ITUB4", "MGLU3"];
const KEEP_ARTICLES_DAYS = 3;
const MAX_ARTICLES = 3000;

// ---------------------------------------------------------------- util

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,PUT,DELETE,OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type,X-Admin-Key,X-Pro-Token",
};

function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...CORS, ...extra },
  });
}

const err = (message, status = 400) => json({ error: message }, status);
const now = () => Date.now();

async function fetchWithTimeout(url, opts = {}, ms = 12000) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), ms);
  try {
    return await fetch(url, {
      ...opts,
      signal: ctrl.signal,
      headers: { "User-Agent": "Mozilla/5.0 (HarpiaNoticias/" + VERSION + ")", Accept: "*/*", ...(opts.headers || {}) },
    });
  } finally {
    clearTimeout(t);
  }
}

async function getJson(url, ms) {
  const r = await fetchWithTimeout(url, {}, ms);
  if (!r.ok) throw new Error(`HTTP ${r.status} em ${new URL(url).host}`);
  return r.json();
}

function brandFor(name) {
  const n = (name || "").toLowerCase();
  if (/(^|\W)(ge|globo esporte)(\W|$)/.test(n) || n.startsWith("ge ")) return { brand: "ge", color: "#06AA48" };
  if (/\bg1\b/.test(n)) return { brand: "G1", color: "#C4170C" };
  if (n.includes("o globo")) return { brand: "O GLOBO", color: "#1A4B8C" };
  if (n.includes("infomoney")) return { brand: "InfoMoney", color: "#0B2F5B" };
  if (n.includes("uol")) return { brand: "UOL", color: "#E6A100" };
  if (n.includes("folha")) return { brand: "Folha", color: "#003F7F" };
  if (n.includes("estad")) return { brand: "Estadão", color: "#1C1C1C" };
  if (n.includes("cnn")) return { brand: "CNN", color: "#CC0000" };
  if (n.includes("bbc")) return { brand: "BBC", color: "#B80000" };
  const word = (name || "?").split(/[\s\-–|]+/)[0].slice(0, 12);
  let h = 0;
  for (const c of word) h = (h * 31 + c.charCodeAt(0)) >>> 0;
  const palette = ["#3559E0", "#00897B", "#8E24AA", "#E65100", "#5D4037", "#2E7D32", "#AD1457", "#455A64"];
  return { brand: word, color: palette[h % palette.length] };
}

// ---------------------------------------------------------------- schema

let schemaReady = false;

async function ensureSchema(env) {
  if (schemaReady) return;
  const db = env.DB;
  await db.batch([
    db.prepare(`CREATE TABLE IF NOT EXISTS sources (
      id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, url TEXT NOT NULL UNIQUE,
      category TEXT NOT NULL DEFAULT 'Geral', enabled INTEGER NOT NULL DEFAULT 1,
      last_fetch INTEGER DEFAULT 0, last_status TEXT DEFAULT '', item_count INTEGER DEFAULT 0,
      created_at INTEGER NOT NULL)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS articles (
      id INTEGER PRIMARY KEY AUTOINCREMENT, source_id INTEGER NOT NULL, title TEXT NOT NULL,
      link TEXT NOT NULL UNIQUE, summary TEXT DEFAULT '', image TEXT DEFAULT '',
      category TEXT NOT NULL, published INTEGER NOT NULL, fetched_at INTEGER NOT NULL,
      pinned INTEGER NOT NULL DEFAULT 0, pinned_at INTEGER DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_articles_pub ON articles(published DESC)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_articles_cat ON articles(category, published DESC)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS pushes (
      id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL,
      topic TEXT NOT NULL DEFAULT 'Geral', link TEXT DEFAULT '', created_at INTEGER NOT NULL)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS kv (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS finance_history (
      symbol TEXT NOT NULL, value REAL NOT NULL, ts INTEGER NOT NULL)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_fin_hist ON finance_history(symbol, ts)`),
  ]);
  const c = await db.prepare("SELECT COUNT(*) AS n FROM sources").first();
  if (!c || c.n === 0) {
    const t = now();
    await db.batch(
      DEFAULT_SOURCES.map(([name, url, cat, en]) =>
        db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,created_at) VALUES (?,?,?,?,?)").bind(name, url, cat, en, t)
      )
    );
  }
  try { await db.prepare("ALTER TABLE sources ADD COLUMN lang TEXT NOT NULL DEFAULT 'pt'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE articles ADD COLUMN lang TEXT NOT NULL DEFAULT 'pt'").run(); } catch (_) {}
  try {
    const intlCount = await db.prepare("SELECT COUNT(*) AS n FROM sources WHERE lang IN ('en','es')").first();
    if (!intlCount || intlCount.n === 0) {
      const t = now();
      const INTL_SOURCES = [
        ["BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml", "Mundo", 1, "en"],
        ["BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml", "Economia", 1, "en"],
        ["ESPN Soccer", "https://www.espn.com/espn/rss/soccer/news", "Futebol", 1, "en"],
        ["TechCrunch", "https://techcrunch.com/feed/", "Tecnologia", 1, "en"],
        ["BBC Mundo", "https://feeds.bbci.co.uk/mundo/rss.xml", "Mundo", 1, "es"],
        ["El País Economía", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/economia/portada", "Economia", 1, "es"],
        ["Marca Fútbol", "https://e00-marca.uecdn.es/rss/futbol/primera-division.xml", "Futebol", 1, "es"],
        ["Xataka", "https://feeds.weblogssl.com/xataka2", "Tecnologia", 1, "es"],
      ];
      await db.batch(
        INTL_SOURCES.map(([name, url, cat, en, lang]) =>
          db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?)").bind(name, url, cat, en, lang, t)
        )
      );
    }
  } catch (_) {}
  try {
    const seeded = await kvGet(env, "niche_catalog_seeded:v1");
    if (!seeded) {
      const t = now();
      const NICHE_SOURCES = [
        ["Omelete · Filmes", "https://www.omelete.com.br/rss/filmes", "Cinema", 1, "pt"],
        ["Jovem Nerd", "https://jovemnerd.com.br/feed/", "Cinema", 1, "pt"],
        ["Variety", "https://variety.com/feed/", "Cinema", 0, "en"],
        ["Espinof", "https://www.espinof.com/feedburner.xml", "Cinema", 0, "es"],
        ["G1 · Pop & Arte", "https://g1.globo.com/rss/g1/pop-arte/", "Entretenimento", 1, "pt"],
        ["Papelpop", "https://www.papelpop.com/feed/", "Entretenimento", 0, "pt"],
        ["Metrópoles · Entretenimento", "https://www.metropoles.com/entretenimento/feed", "Entretenimento", 1, "pt"],
        ["BBC Entertainment", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml", "Entretenimento", 0, "en"],
        ["The Enemy", "https://www.theenemy.com.br/rss", "Games", 1, "pt"],
        ["IGN Brasil", "https://br.ign.com/feed.xml", "Games", 1, "pt"],
        ["Voxel · TecMundo", "https://www.tecmundo.com.br/rss/voxel", "Games", 0, "pt"],
        ["IGN US", "https://feeds.feedburner.com/ign/all", "Games", 0, "en"],
        ["3DJuegos", "https://www.3djuegos.com/universo/rss/rss.php", "Games", 0, "es"],
        ["G1 · Ciência e Saúde", "https://g1.globo.com/rss/g1/ciencia-e-saude/", "Ciência & Saúde", 1, "pt"],
        ["Canaltech · Ciência", "https://canaltech.com.br/rss/ciencia/", "Ciência & Saúde", 1, "pt"],
        ["BBC Health", "https://feeds.bbci.co.uk/news/health/rss.xml", "Ciência & Saúde", 0, "en"],
        ["Agencia SINC", "https://www.agenciasinc.es/rss/noticias", "Ciência & Saúde", 0, "es"],
        ["AutoEsporte", "https://autoesporte.globo.com/rss/autoesporte/", "Carros", 1, "pt"],
        ["Motor1 Brasil", "https://motor1.uol.com.br/rss/news/all/", "Carros", 1, "pt"],
        ["Quatro Rodas", "https://quatrorodas.abril.com.br/feed/", "Carros", 0, "pt"],
        ["TMDQA · Música", "https://www.tenhomaisdiscosqueamigos.com/feed/", "Música", 1, "pt"],
        ["Rolling Stone Brasil", "https://rollingstone.com.br/feed/", "Música", 1, "pt"],
  ["Notícias da TV", "https://noticiasdatv.uol.com.br/feed/ultimas-noticias.xml", "Novelas & TV", 1, "pt"],
  ["NaTelinha", "https://natelinha.uol.com.br/rss.php", "Novelas & TV", 1, "pt"],
  ["F5 Folha", "https://feeds.folha.uol.com.br/f5/rss091.xml", "Novelas & TV", 1, "pt"],
  ["Purepeople", "https://www.purepeople.com.br/rss/noticias.xml", "Novelas & TV", 1, "pt"],
        ["Pitchfork", "https://pitchfork.com/feed/feed-news/rss", "Música", 0, "en"],
      ];
      await db.batch(
        NICHE_SOURCES.map(([name, url, cat, en, lang]) =>
          db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?)").bind(name, url, cat, en, lang, t)
        )
      );
      await kvSet(env, "niche_catalog_seeded:v1", true);
    }
  } catch (_) {}
  try {
    const mig28 = await kvGet(env, "niche_defaults_enabled:v28");
    if (!mig28) {
      const t = now();
      const NOVELAS_DEFAULT = [
        ["Notícias da TV", "https://noticiasdatv.uol.com.br/feed/ultimas-noticias.xml", "Novelas & TV", 1, "pt"],
        ["NaTelinha", "https://natelinha.uol.com.br/rss.php", "Novelas & TV", 1, "pt"],
        ["F5 Folha", "https://feeds.folha.uol.com.br/f5/rss091.xml", "Novelas & TV", 1, "pt"],
        ["Purepeople", "https://www.purepeople.com.br/rss/noticias.xml", "Novelas & TV", 1, "pt"],
      ];
      const ENABLE_BY_DEFAULT = [
        "https://www.omelete.com.br/rss/filmes",
        "https://jovemnerd.com.br/feed/",
        "https://g1.globo.com/rss/g1/pop-arte/",
        "https://www.metropoles.com/entretenimento/feed",
        "https://www.theenemy.com.br/rss",
        "https://br.ign.com/feed.xml",
        "https://g1.globo.com/rss/g1/ciencia-e-saude/",
        "https://canaltech.com.br/rss/ciencia/",
        "https://autoesporte.globo.com/rss/autoesporte/",
        "https://motor1.uol.com.br/rss/news/all/",
        "https://www.tenhomaisdiscosqueamigos.com/feed/",
        "https://rollingstone.com.br/feed/",
        "https://noticiasdatv.uol.com.br/feed/ultimas-noticias.xml",
        "https://natelinha.uol.com.br/rss.php",
        "https://feeds.folha.uol.com.br/f5/rss091.xml",
        "https://www.purepeople.com.br/rss/noticias.xml",
      ];
      await db.batch([
        ...NOVELAS_DEFAULT.map(([name, url, cat, en, lang]) =>
          db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?)").bind(name, url, cat, en, lang, t)
        ),
        ...ENABLE_BY_DEFAULT.map((u) =>
          db.prepare("UPDATE sources SET enabled=1 WHERE url=?").bind(u)
        ),
      ]);
      await kvSet(env, "niche_defaults_enabled:v28", true);
    }
  } catch (_) {}
  try {
    const mig40 = await kvGet(env, "extra_catalog_v40");
    if (!mig40) {
      const t = now();
      // v0.40 — Novas categorias e fontes extras no retaguarda (TODAS inativas por padrão: enabled = 0)
      const EXTRA_SOURCES_V40 = [
        ["Space Today", "https://spacetoday.com.br/feed/", "Astronomia", 0, "pt"],
        ["Canaltech - Espaço", "https://canaltech.com.br/rss/espaco/", "Astronomia", 0, "pt"],
        ["Olhar Digital - Ciência e Espaço", "https://olhardigital.com.br/editorias/ciencia-e-espaco/feed/", "Astronomia", 0, "pt"],
        ["NASA Breaking News", "https://www.nasa.gov/rss/dyn/breaking_news.rss", "Astronomia", 0, "en"],
        ["Melhores Destinos", "https://www.melhoresdestinos.com.br/feed", "Viagens", 0, "pt"],
        ["Viaje na Viagem", "https://www.viajenaviagem.com/feed/", "Viagens", 0, "pt"],
        ["Panelinha", "https://www.panelinha.com.br/rss", "Gastronomia", 0, "pt"],
        ["TudoGostoso Blog", "https://blog.tudogostoso.com.br/feed/", "Gastronomia", 0, "pt"],
        ["Canal Rural", "https://www.canalrural.com.br/feed/", "Agro", 0, "pt"],
        ["Globo Rural", "https://globorural.globo.com/rss/globorural", "Agro", 0, "pt"],
        ["Exame Carreira", "https://exame.com/carreira/feed/", "Carreira", 0, "pt"],
        ["Você S/A", "https://vocesa.abril.com.br/feed/", "Carreira", 0, "pt"],
        ["TecMundo", "https://rss.tecmundo.com.br/feed", "Tecnologia", 0, "pt"],
        ["Canaltech", "https://canaltech.com.br/rss/", "Tecnologia", 0, "pt"],
        ["Olhar Digital", "https://olhardigital.com.br/feed/", "Tecnologia", 0, "pt"],
        ["CNN Brasil", "https://www.cnnbrasil.com.br/feed/", "Brasil", 0, "pt"],
        ["BBC Brasil", "https://feeds.bbci.co.uk/portuguese/rss.xml", "Mundo", 0, "pt"],
        ["Metrópoles Brasil", "https://www.metropoles.com/brasil/feed", "Brasil", 0, "pt"],
      ];
      await db.batch(
        EXTRA_SOURCES_V40.map(([name, url, cat, en, lang]) =>
          db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?)").bind(name, url, cat, en, lang, t)
        )
      );
      await kvSet(env, "extra_catalog_v40", true);
    }
  } catch (_) {}
  try {
    const mig41 = await kvGet(env, "extra_catalog_v41");
    if (!mig41) {
      const t = now();
      // v0.41 — Expande para ~75 fontes ativas em rodízio de 30 min cobrindo todos os nichos (incl. Medicina, Astronomia, Viagens, Gastronomia, Agro, Carreira)
      const EXTRA_SOURCES_V41 = [
        ["Drauzio Varella", "https://drauziovarella.uol.com.br/feed/", "Ciência & Saúde", 1, "pt"],
        ["Veja Saúde", "https://saude.abril.com.br/feed/", "Ciência & Saúde", 1, "pt"],
        ["Medscape Português", "https://portugues.medscape.com/cx/rssfeeds/2700.xml", "Ciência & Saúde", 0, "pt"],
        ["Superinteressante", "https://super.abril.com.br/feed/", "Ciência & Saúde", 1, "pt"],
        ["Olhar Digital - Medicina", "https://olhardigital.com.br/editorias/medicina-e-saude/feed/", "Ciência & Saúde", 1, "pt"],
        ["Galileu", "https://revistagalileu.globo.com/rss/galileu/", "Astronomia", 1, "pt"],
        ["Inovação Tecnológica", "https://www.inovacaotecnologica.com.br/boletim/rss.xml", "Tecnologia", 1, "pt"],
        ["AutoPapo", "https://autopapo.com.br/noticia/feed/", "Carros", 1, "pt"],
        ["Flow Games", "https://flowgames.gg/feed/", "Games", 1, "pt"],
        ["AdoroCinema", "https://www.adorocinema.com/rss/noticias.xml", "Cinema", 1, "pt"],
        ["Viagem e Turismo", "https://viagemeturismo.abril.com.br/feed/", "Viagens", 1, "pt"],
        ["Paladar Estadão", "https://www.estadao.com.br/arc/outboundfeeds/feeds/rss/sections/paladar/", "Gastronomia", 1, "pt"],
        ["Agrolink", "https://www.agrolink.com.br/rss/noticias.xml", "Agro", 1, "pt"],
        ["Pequenas Empresas & Grandes Negócios", "https://revistapegn.globo.com/rss/pegn/", "Carreira", 1, "pt"],
      ];
      await db.batch([
        ...EXTRA_SOURCES_V41.map(([name, url, cat, en, lang]) =>
          db.prepare("INSERT OR IGNORE INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?)").bind(name, url, cat, en, lang, t)
        ),
        // Ativa as fontes PT-BR curadas (preservando O Globo inativo por paywall)
        db.prepare("UPDATE sources SET enabled=1 WHERE COALESCE(lang,'pt')='pt' AND url NOT LIKE '%oglobo.globo.com%'"),
      ]);
      await kvSet(env, "extra_catalog_v41", true);
    }
    const mig43Lang = (await kvGet(env, "medscape_cleanup_v43"))?.value;
    if (!mig43Lang) {
      await db.batch([
        db.prepare("UPDATE sources SET enabled=0 WHERE url LIKE '%medscape.com%'"),
        db.prepare("DELETE FROM articles WHERE source_id IN (SELECT id FROM sources WHERE url LIKE '%medscape.com%')"),
      ]);
      await kvSet(env, "medscape_cleanup_v43", true);
    }
  } catch (_) {}
  schemaReady = true;
}

const VOLATILE_KV_PREFIXES = ["sports:", "radar:", "news:team:", "weather:", "geo:", "revgeo:", "stories:", "currency:", "cur_hist:", "exchange:", "macro:", "daily_audio:", "job:", "rss:", "reader:"];
const MEM_KV = new Map();
const RECORDED_FINALS = new Set();

function isVolatileKv(k) {
  const s = String(k || "");
  return VOLATILE_KV_PREFIXES.some((p) => s.startsWith(p));
}

function edgeCacheUrl(k) {
  return "https://harpia-cache.internal/" + encodeURIComponent(String(k));
}

async function kvGet(env, k) {
  if (isVolatileKv(k)) {
    const m = MEM_KV.get(k);
    if (m) return m;
    try {
      const resp = await caches.default.match(edgeCacheUrl(k));
      if (resp) {
        const parsed = await resp.json();
        if (parsed && typeof parsed === "object" && "value" in parsed) {
          if (MEM_KV.size > 400) MEM_KV.clear();
          MEM_KV.set(k, parsed);
          return parsed;
        }
      }
    } catch (_) {}
    return null;
  }
  try {
    const r = await env.DB.prepare("SELECT v, updated_at FROM kv WHERE k=?").bind(k).first();
    if (!r) return null;
    return { value: JSON.parse(r.v), updated_at: r.updated_at };
  } catch {
    return null;
  }
}

async function kvSet(env, k, value) {
  const entry = { value, updated_at: now() };
  if (isVolatileKv(k)) {
    if (MEM_KV.size > 400) MEM_KV.clear();
    MEM_KV.set(k, entry);
    try {
      const ttlS = String(k).startsWith("sports:sb:") || String(k).startsWith("sports:match:") ? 120 : 3600;
      const resp = new Response(JSON.stringify(entry), {
        headers: { "Content-Type": "application/json", "Cache-Control": `public, max-age=${ttlS}` },
      });
      await caches.default.put(edgeCacheUrl(k), resp);
    } catch (_) {}
    return;
  }
  try {
    await env.DB.prepare("INSERT INTO kv (k,v,updated_at) VALUES (?,?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at")
      .bind(k, JSON.stringify(value), entry.updated_at)
      .run();
  } catch (_) {}
}

async function setJob(env, job, ok, message) {
  const prev = (await kvGet(env, "job:" + job))?.value || {};
  await kvSet(env, "job:" + job, {
    ok,
    message: message || (ok ? "OK" : "Erro"),
    last_run: now(),
    last_ok: ok ? now() : prev.last_ok || 0,
  });
}

// ---------------------------------------------------------------- jobs: RSS

function looksLikeEnglishTitle(title) {
  const s = String(title || "").trim();
  if (!s) return false;
  // Se tiver acentuação típica do português ou palavras funcionais fortes de PT, é português
  if (/[áàâãéêíóôõúçÁÀÂÃÉÊÍÓÔÕÚÇ]/.test(s)) return false;
  if (/\b(que|para|com|dos|das|nos|nas|pelo|pela|sobre|ap[oó]s|contra|entre|mais|menos|como|onde|quando|quem|seu|sua|seus|suas|pode|podem|diz|afirma|anuncia|confirma|aprova|revela|mostra|novo|nova|novos|novas)\b/i.test(s)) return false;
  const enMatches = s.match(/\b(the|after|before|with|from|for|may|could|would|should|into|over|under|their|have|been|will|were|what|when|where|during|against|between|through|without|study|patients|surgery|shows|finds|says|report|why|how)\b/gi);
  return (enMatches ? enMatches.length : 0) >= 2;
}

async function fetchSource(env, src) {
  const r = await fetchWithTimeout(src.url, { headers: { Accept: "application/rss+xml, application/atom+xml, application/xml, text/xml, */*" } });
  if (!r.ok) throw new Error("HTTP " + r.status);
  const xml = await r.text();
  const t = now();
  const cutoff = t - KEEP_ARTICLES_DAYS * 86400e3;
  // v0.44 D1-opt: pega no máximo 20 itens recentes e descarta artigos mais velhos que KEEP_ARTICLES_DAYS
  // ANTES de inserir (evita o loop infinito de inserir e apagar matérias velhas a cada cron!)
  const rawItems = parseFeed(xml).slice(0, 12);
  if (!rawItems.length) throw new Error("Feed vazio ou inválido");
  const srcLang = src.lang || "pt";
  const freshItems = rawItems.filter((it) => {
    if (srcLang === "pt" && looksLikeEnglishTitle(it.title)) return false;
    const pub = it.published && it.published <= t + 3600e3 ? it.published : t;
    return pub >= cutoff;
  });
  if (!freshItems.length) return 0;

  // Filtra links que já estão no D1 antes de tentar INSERT (economiza rows_written no D1)
  const links = freshItems.map((it) => it.link).filter(Boolean);
  let existing = new Set();
  if (links.length) {
    const placeholders = links.map(() => "?").join(",");
    const exRes = await env.DB.prepare(`SELECT link FROM articles WHERE link IN (${placeholders})`).bind(...links).all();
    existing = new Set((exRes.results || []).map((row) => row.link));
  }
  const newItems = freshItems.filter((it) => it.link && !existing.has(it.link));
  if (!newItems.length) return 0;

  const stmt = env.DB.prepare(
    `INSERT OR IGNORE INTO articles (source_id,title,link,summary,image,category,published,fetched_at,lang)
     VALUES (?,?,?,?,?,?,?,?,?)`
  );
  await env.DB.batch(
    newItems.map((it) =>
      stmt.bind(src.id, it.title, it.link, it.summary, it.image, src.category, it.published && it.published <= t + 3600e3 ? it.published : t, t, srcLang)
    )
  );
  return newItems.length;
}

async function runRss(env, onlyId) {
  // v0.46 D1-opt: cadência de 60 min de dia e 2h de madrugada (00h–06h BRT)
  const brtHour = new Date(now() - 3 * 3600e3).getUTCHours();
  const cadenceMin = brtHour < 6 ? 120 : 60;
  const staleBefore = now() - cadenceMin * 60_000;
  const q = onlyId
    ? env.DB.prepare("SELECT * FROM sources WHERE id=?").bind(onlyId)
    : env.DB.prepare("SELECT * FROM sources WHERE enabled=1 AND (last_fetch IS NULL OR last_fetch < ?) ORDER BY last_fetch ASC LIMIT 18").bind(staleBefore);
  const { results: sources } = await q.all();
  let ok = 0, fail = 0, total = 0;
  const errors = [];
  for (let i = 0; i < sources.length; i += 6) {
    const chunk = sources.slice(i, i + 6);
    const res = await Promise.allSettled(chunk.map((s) => fetchSource(env, s)));
    const upd = [];
    res.forEach((r, j) => {
      const s = chunk[j];
      if (r.status === "fulfilled") {
        ok++;
        total += r.value;
        upd.push(env.DB.prepare("UPDATE sources SET last_fetch=?, last_status='OK', item_count=? WHERE id=?").bind(now(), r.value, s.id));
      } else {
        fail++;
        const msg = String(r.reason?.message || r.reason).slice(0, 120);
        errors.push(`${s.name}: ${msg}`);
        upd.push(env.DB.prepare("UPDATE sources SET last_fetch=?, last_status=? WHERE id=?").bind(now(), "Erro: " + msg, s.id));
      }
    });
    if (upd.length) await env.DB.batch(upd);
  }
  if (!onlyId) {
    if (sources.length > 0) {
      // Roda a limpeza de artigos antigos apenas 1x a cada 6 horas (em vez de a cada 10 min)
      const lastCleanup = (await kvGet(env, "meta:rss_last_cleanup"))?.value || 0;
      if (now() - Number(lastCleanup) > 6 * 3600e3) {
        const cutoff = now() - KEEP_ARTICLES_DAYS * 86400e3;
        await env.DB.batch([
          env.DB.prepare("DELETE FROM articles WHERE pinned=0 AND published < ?").bind(cutoff),
          env.DB.prepare(
            `DELETE FROM articles WHERE pinned=0 AND id NOT IN (SELECT id FROM articles ORDER BY published DESC LIMIT ${MAX_ARTICLES})`
          ),
        ]);
        await kvSet(env, "meta:rss_last_cleanup", now());
      }
      const okAll = ok > 0;
      const message = fail ? `${ok}/${sources.length} fontes OK` : "OK";
      await setJob(env, "rss", okAll, message);
      await kvSet(env, "rss:errors", errors.length ? errors.slice(0, 20) : []);
    } else {
      await setJob(env, "rss", true, `Em dia (< ${cadenceMin} min)`);
    }
  }
  return { ok, fail, total, errors };
}

// ---------------------------------------------------------------- jobs: finanças

function fmtBRL(v, digits = 2) {
  return "R$ " + Number(v).toLocaleString("pt-BR", { minimumFractionDigits: digits, maximumFractionDigits: digits });
}
function fmtPts(v) {
  return Math.round(Number(v)).toLocaleString("pt-BR") + " pts";
}

const GLOBAL_INDICES = [
  { ticker: "^BVSP", symbol: "IBOV", name: "Ibovespa" },
  { ticker: "^GSPC", symbol: "SP500", name: "S&P 500" },
  { ticker: "^IXIC", symbol: "NASDAQ", name: "Nasdaq" },
  { ticker: "^DJI", symbol: "DOW", name: "Dow Jones" },
  { ticker: "^STOXX50E", symbol: "EUR50", name: "Euro Stoxx 50" },
];

async function fetchYahooIndex(ticker) {
  const d = await getJson(`https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(ticker)}?range=1d&interval=15m`, 10000);
  const m = d.chart?.result?.[0]?.meta;
  if (!m?.regularMarketPrice) throw new Error(`${ticker} indisponível`);
  const prev = m.chartPreviousClose || m.previousClose || m.regularMarketPrice;
  return { value: m.regularMarketPrice, change: ((m.regularMarketPrice - prev) / prev) * 100 };
}

async function fetchIndices(env) {
  const out = [];
  const res = await Promise.allSettled(GLOBAL_INDICES.map((item) => fetchYahooIndex(item.ticker)));
  res.forEach((r, i) => {
    const item = GLOBAL_INDICES[i];
    if (r.status === "fulfilled") {
      out.push({ symbol: item.symbol, name: item.name, value: r.value.value, display: fmtPts(r.value.value), change: r.value.change });
    }
  });
  if (!out.some((q) => q.symbol === "IBOV")) {
    try {
      const token = env.BRAPI_TOKEN ? `?token=${env.BRAPI_TOKEN}` : "";
      const d = await getJson(`https://brapi.dev/api/quote/%5EBVSP${token}`, 10000);
      const q = d.results?.[0];
      if (q?.regularMarketPrice) {
        out.unshift({ symbol: "IBOV", name: "Ibovespa", value: q.regularMarketPrice, display: fmtPts(q.regularMarketPrice), change: q.regularMarketChangePercent ?? 0 });
      }
    } catch (_) {}
  }
  return out;
}

async function backfillCurrencyHistory(env, pair, symbol, yahooTicker) {
  try {
    const cnt = await env.DB.prepare("SELECT COUNT(*) AS n FROM finance_history WHERE symbol=?").bind(symbol).first();
    if ((cnt?.n || 0) >= 5) return;
    let stmts = [];
    try {
      const arr = await getJson(`https://economia.awesomeapi.com.br/json/daily/${pair}/20`, 8000);
      if (Array.isArray(arr) && arr.length) {
        stmts = arr.reverse().map((it) => {
          const val = parseFloat(it.bid);
          const ts = Number(it.timestamp) * 1000;
          if (!Number.isFinite(val) || !Number.isFinite(ts)) return null;
          return env.DB.prepare("INSERT INTO finance_history (symbol,value,ts) VALUES (?,?,?)").bind(symbol, val, ts);
        }).filter(Boolean);
      }
    } catch (_) {}
    if (!stmts.length && yahooTicker) {
      const y = await getJson(`https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(yahooTicker)}?range=1mo&interval=1d`, 8000);
      const res = y.chart?.result?.[0];
      const tsArr = res?.timestamp || [];
      const closes = res?.indicators?.quote?.[0]?.close || [];
      stmts = tsArr.map((sec, i) => {
        const val = closes[i];
        if (!Number.isFinite(val)) return null;
        return env.DB.prepare("INSERT INTO finance_history (symbol,value,ts) VALUES (?,?,?)").bind(symbol, val, sec * 1000);
      }).filter(Boolean);
    }
    if (stmts.length) await env.DB.batch(stmts);
  } catch (_) {}
}

async function fetchStocks(env) {
  const list = env.BRAPI_TOKEN ? STOCKS : FREE_STOCKS;
  const token = env.BRAPI_TOKEN ? `?token=${env.BRAPI_TOKEN}` : "";
  const out = [];
  try {
    const d = await getJson(`https://brapi.dev/api/quote/${list.join(",")}${token}`, 10000);
    for (const q of d.results || []) {
      if (q.regularMarketPrice == null) continue;
      out.push({ symbol: q.symbol, name: q.shortName || q.symbol, value: q.regularMarketPrice, change: q.regularMarketChangePercent ?? 0 });
    }
  } catch (_) {
    // brapi sem token às vezes só aceita 1 ticker por chamada
    const res = await Promise.allSettled(list.map((s) => getJson(`https://brapi.dev/api/quote/${s}${token}`, 8000)));
    for (const r of res) {
      const q = r.status === "fulfilled" ? r.value.results?.[0] : null;
      if (q?.regularMarketPrice != null)
        out.push({ symbol: q.symbol, name: q.shortName || q.symbol, value: q.regularMarketPrice, change: q.regularMarketChangePercent ?? 0 });
    }
  }
  return out;
}

async function runFinance(env) {
  const quotes = [];
  const problems = [];
  const fxDefs = [
    ["USDBRL", "USDBRL=X", "USD", "Dólar", 2],
    ["EURBRL", "EURBRL=X", "EUR", "Euro", 2],
    ["BTCBRL", "BTC-BRL", "BTC", "Bitcoin", 0],
  ];
  try {
    const d = await getJson("https://economia.awesomeapi.com.br/json/last/USD-BRL,EUR-BRL,BTC-BRL", 8000);
    for (const [k, _, sym, name, dg] of fxDefs) {
      const q = d[k];
      if (!q) continue;
      const v = parseFloat(q.bid);
      if (!Number.isFinite(v) || v <= 0) continue;
      quotes.push({ symbol: sym, name, value: v, display: fmtBRL(v, dg), change: parseFloat(q.pctChange) || 0 });
    }
  } catch (e) {
    problems.push("AwesomeAPI: " + e.message);
  }
  const missingFx = fxDefs.filter(([, , sym]) => !quotes.some((q) => q.symbol === sym && q.value > 0));
  if (missingFx.length) {
    const res = await Promise.allSettled(missingFx.map(([, ySym]) => fetchYahooIndex(ySym)));
    res.forEach((r, i) => {
      const [, , sym, name, dg] = missingFx[i];
      if (r.status === "fulfilled" && r.value?.value > 0) {
        quotes.push({ symbol: sym, name, value: r.value.value, display: fmtBRL(r.value.value, dg), change: r.value.change });
      }
    });
  }
  // v0.52 — Fallback sem geo-block para BTC (data-api.binance.vision + Mercado Bitcoin BRL 24h)
  if (!quotes.some((q) => q.symbol === "BTC" && q.value > 0)) {
    try {
      const tk = await getJson("https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCBRL", 6000);
      const lp = Number(tk?.lastPrice);
      const pct = Number(tk?.priceChangePercent);
      if (Number.isFinite(lp) && lp > 0) {
        quotes.push({ symbol: "BTC", name: "Bitcoin", value: lp, display: fmtBRL(lp, 0), change: Number.isFinite(pct) ? pct : 0 });
      }
    } catch (_) {}
  }
  if (!quotes.some((q) => q.symbol === "BTC" && q.value > 0)) {
    try {
      const mbArr = await getJson("https://api.mercadobitcoin.net/api/v4/tickers?symbols=BTC-BRL", 6000);
      const it = Array.isArray(mbArr) ? mbArr[0] : null;
      const lp = Number(it?.last);
      const op = Number(it?.open);
      if (Number.isFinite(lp) && lp > 0) {
        const pct = Number.isFinite(op) && op > 0 ? ((lp - op) / op) * 100 : 0;
        quotes.push({ symbol: "BTC", name: "Bitcoin", value: lp, display: fmtBRL(lp, 0), change: pct });
      }
    } catch (_) {}
  }
  try {
    const idxs = await fetchIndices(env);
    quotes.unshift(...idxs);
  } catch (e) {
    problems.push("Índices: " + e.message);
  }
  let stocks = [];
  try {
    stocks = await fetchStocks(env);
  } catch (e) {
    problems.push("Ações: " + e.message);
  }
  if (!quotes.length && !stocks.length) {
    await setJob(env, "finance", false, problems.join(" | ") || "Sem dados");
    return;
  }
  const order = { IBOV: 0, USD: 1, SP500: 2, NASDAQ: 3, DOW: 4, EUR50: 5, BTC: 6, EUR: 7 };
  quotes.sort((a, b) => (order[a.symbol] ?? 9) - (order[b.symbol] ?? 9));
  const prev = (await kvGet(env, "finance"))?.value || {};
  const keepOld = (list, old) => {
    const have = new Set(list.map((q) => q.symbol));
    return [...list, ...(old || []).filter((q) => !have.has(q.symbol))];
  };
  await kvSet(env, "finance", {
    quotes: keepOld(quotes, prev.quotes),
    stocks: stocks.length ? stocks : prev.stocks || [],
    updated_at: now(),
  });
  const t = now();
  await Promise.all([
    backfillCurrencyHistory(env, "USD-BRL", "USD", "USDBRL=X"),
    backfillCurrencyHistory(env, "EUR-BRL", "EUR", "EURBRL=X"),
    backfillCurrencyHistory(env, "BTC-BRL", "BTC", "BTC-BRL"),
  ]);
  const lastFinRow = await env.DB.prepare("SELECT MAX(ts) AS ts FROM finance_history").first().catch(() => null);
  const lastFinHist = Number(lastFinRow?.ts || 0);
  if (t - lastFinHist >= 60 * 60_000) {
    await env.DB.batch([
      ...quotes.map((q) => env.DB.prepare("INSERT INTO finance_history (symbol,value,ts) VALUES (?,?,?)").bind(q.symbol, q.value, t)),
      env.DB.prepare("DELETE FROM finance_history WHERE ts < ?").bind(t - 25 * 86400e3),
    ]);
  }
  await setJob(env, "finance", true, problems.length ? "Parcial: " + problems.join(" | ") : "OK");
}

// ---------------------------------------------------------------- jobs: clima

const WEATHER = {
  0: ["Céu limpo", "sun"], 1: ["Predomínio de sol", "sun"], 2: ["Parcialmente nublado", "partly"], 3: ["Nublado", "cloud"],
  45: ["Neblina", "fog"], 48: ["Neblina", "fog"], 51: ["Garoa fraca", "drizzle"], 53: ["Garoa", "drizzle"], 55: ["Garoa forte", "drizzle"],
  56: ["Garoa congelante", "drizzle"], 57: ["Garoa congelante", "drizzle"], 61: ["Chuva fraca", "rain"], 63: ["Chuva", "rain"],
  65: ["Chuva forte", "rain"], 66: ["Chuva congelante", "rain"], 67: ["Chuva congelante", "rain"], 71: ["Neve fraca", "snow"],
  73: ["Neve", "snow"], 75: ["Neve forte", "snow"], 77: ["Granizo fino", "snow"], 80: ["Pancadas de chuva", "rain"],
  81: ["Pancadas de chuva", "rain"], 82: ["Pancadas fortes", "rain"], 85: ["Neve", "snow"], 86: ["Neve forte", "snow"],
  95: ["Trovoadas", "storm"], 96: ["Trovoadas com granizo", "storm"], 99: ["Trovoadas com granizo", "storm"],
};

async function getWeather(env, lat, lon, force = false) {
  const la = Math.round(lat * 100) / 100;
  const lo = Math.round(lon * 100) / 100;
  const key = `weather:v4:${la},${lo}`;
  const cached = await kvGet(env, key);
  if (!force && cached && now() - cached.updated_at < 10 * 60e3) return cached.value;
  const d = await getJson(
    `https://api.open-meteo.com/v1/forecast?latitude=${la}&longitude=${lo}&current=temperature_2m,weather_code,is_day,relative_humidity_2m,apparent_temperature,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max&forecast_days=7&timezone=auto`,
    10000
  );
  const c = d.current;
  const [desc, icon] = WEATHER[c.weather_code] || ["—", "cloud"];
  const curHourPrefix = String(c.time || "").slice(0, 13);
  const hTimes = d.hourly?.time || [];
  let startIdx = hTimes.findIndex((t) => t.slice(0, 13) >= curHourPrefix);
  if (startIdx < 0) startIdx = 0;
  const hourly = [];
  for (let i = startIdx; i < Math.min(startIdx + 12, hTimes.length); i++) {
    const [, hIcon] = WEATHER[d.hourly?.weather_code?.[i]] || ["", "cloud"];
    hourly.push({
      time: String(hTimes[i]).slice(11, 16),
      temp: Math.round(d.hourly?.temperature_2m?.[i] ?? c.temperature_2m),
      rain: Math.round(d.hourly?.precipitation_probability?.[i] ?? 0),
      icon: hIcon,
    });
  }
  const dTimes = d.daily?.time || [];
  const daily = dTimes.map((dt, i) => {
    const [dDesc, dIcon] = WEATHER[d.daily?.weather_code?.[i]] || ["", "cloud"];
    return {
      date: dt,
      max: Math.round(d.daily?.temperature_2m_max?.[i] ?? c.temperature_2m),
      min: Math.round(d.daily?.temperature_2m_min?.[i] ?? c.temperature_2m),
      rain: Math.round(d.daily?.precipitation_probability_max?.[i] ?? 0),
      description: dDesc,
      icon: dIcon,
    };
  });
  const feelsRound = Math.round(c.apparent_temperature);
  const code = Number(c.weather_code);
  const nextRain = Math.max(0, ...hourly.slice(0, 3).map((h) => h.rain || 0));
  let alert = null;
  if ([95, 96, 99].includes(code)) {
    alert = {
      level: "severe",
      title: "Alerta de temporal",
      message: "Trovoadas com risco de chuva forte e descargas elétricas na sua região.",
    };
  } else if ([65, 82].includes(code)) {
    alert = {
      level: "warning",
      title: "Chuva forte agora",
      message: "Pancadas intensas na sua região. Atenção a pontos de alagamento.",
    };
  } else if (feelsRound >= 39) {
    alert = {
      level: "heat",
      title: "Calor intenso",
      message: `Sensação térmica de ${feelsRound}°C. Hidrate-se e evite sol forte.`,
    };
  } else if (nextRain >= 80) {
    alert = {
      level: "rain",
      title: "Chuva prevista em breve",
      message: `Chance de ${nextRain}% de chuva nas próximas horas.`,
    };
  }
  let cityName = "";
  try {
    const gKey = `revgeo:v2:${Number(lat).toFixed(3)},${Number(lon).toFixed(3)}`;
    const gCached = await kvGet(env, gKey);
    const isGenericRegion = (s) => /regi[aã]o\s+metropolitana|mesorregi[aã]o|microrregi[aã]o|grande\s+rio/i.test(String(s || ""));
    if (gCached && now() - gCached.updated_at < 24 * 3600e3 && !isGenericRegion(gCached.value)) {
      cityName = gCached.value || "";
    } else {
      const rg = await getJson(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${lat}&longitude=${lon}&localityLanguage=pt`, 5000).catch(() => null);
      const uf = (rg?.principalSubdivisionCode || "").split("-").pop() || "";
      const admins = (rg?.localityInfo?.administrative || [])
        .filter((a) => a && a.name && !isGenericRegion(a.name) && Number(a.adminLevel || 0) >= 7 && Number(a.adminLevel || 0) <= 10)
        .sort((a, b) => Number(b.adminLevel || 0) - Number(a.adminLevel || 0));
      let city = [rg?.locality, rg?.city, admins[0]?.name].find((c) => c && !isGenericRegion(c)) || "";
      if (!city || isGenericRegion(city)) {
        const nom = await getJson(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${lat}&lon=${lon}&accept-language=pt-BR`, 5000).catch(() => null);
        const addr = nom?.address || {};
        city = addr.city || addr.town || addr.municipality || addr.village || addr.suburb || "";
      }
      cityName = city ? (uf && uf.length <= 3 ? `${city}, ${uf}` : city) : "";
      if (cityName) await kvSet(env, gKey, cityName);
    }
  } catch (_) {}
  const w = {
    city: cityName,
    temp: Math.round(c.temperature_2m),
    feels: feelsRound,
    humidity: c.relative_humidity_2m,
    wind_speed: Number.isFinite(Number(c.wind_speed_10m)) ? Number(c.wind_speed_10m) : 0,
    wind_dir: Number.isFinite(Number(c.wind_direction_10m)) ? Number(c.wind_direction_10m) : 0,
    description: desc,
    icon,
    is_day: c.is_day === 1,
    max: Math.round(d.daily?.temperature_2m_max?.[0] ?? c.temperature_2m),
    min: Math.round(d.daily?.temperature_2m_min?.[0] ?? c.temperature_2m),
    alert,
    hourly,
    daily,
    updated_at: now(),
  };
  await kvSet(env, key, w);
  return w;
}

function defaultLatLon(env) {
  return [parseFloat(env.DEFAULT_LAT || "-23.55"), parseFloat(env.DEFAULT_LON || "-46.63")];
}

async function runWeather(env) {
  try {
    const [la, lo] = defaultLatLon(env);
    await getWeather(env, la, lo, true);
    await setJob(env, "weather", true, "OK");
  } catch (e) {
    await setJob(env, "weather", false, String(e.message || e));
  }
}

async function runAll(env) {
  const results = await Promise.allSettled([runRss(env), runFinance(env), runWeather(env), generateAutoBriefing(env, false)]);
  // v0.15: agrupa notícias de várias fontes e gera os resumos com IA (se o binding AI existir)
  try { await buildStories(env, { useAi: true, aiBudget: 6 }); } catch (_) {}
  await cleanupTtsCache(env);
  if (results[0].status === "rejected") await setJob(env, "rss", false, String(results[0].reason?.message || results[0].reason));
  if (results[1].status === "rejected") await setJob(env, "finance", false, String(results[1].reason?.message || results[1].reason));
}

// ---------------------------------------------------------------- consultas

const ARTICLE_COLS = `a.id, a.title, a.link, a.summary, a.image, a.category, a.published, a.pinned, s.name AS source`;

function shapeArticle(r) {
  const b = brandFor(r.source);
  return {
    id: r.id,
    title: r.title,
    link: r.link,
    summary: r.summary || "",
    image: r.image || "",
    category: r.category,
    published: r.published,
    pinned: !!r.pinned,
    source: r.source || "",
    brand: b.brand,
    color: b.color,
  };
}

async function queryArticles(env, { categories, q, limit = 30, before, withImage, includeHidden = false, pinnedOnly = false, lang = null }) {
  const where = [];
  const binds = [];
  if (!includeHidden) where.push("a.hidden=0");
  if (pinnedOnly) where.push("a.pinned=1");
  if (categories && categories.length) {
    where.push(`a.category IN (${categories.map(() => "?").join(",")})`);
    binds.push(...categories);
  }
  if (q) {
    where.push("(a.title LIKE ? OR a.summary LIKE ?)");
    binds.push(`%${q}%`, `%${q}%`);
  }
  if (before) {
    where.push("a.published < ?");
    binds.push(Number(before));
  }
  if (withImage) where.push("a.image <> ''");
  const normLang = lang === "en" || lang === "es" || lang === "pt" ? lang : null;
  if (normLang) {
    where.push("COALESCE(a.lang, 'pt') = ?");
    binds.push(normLang);
  }
  const sql = `SELECT ${ARTICLE_COLS} FROM articles a LEFT JOIN sources s ON s.id=a.source_id
    ${where.length ? "WHERE " + where.join(" AND ") : ""}
    ORDER BY ${pinnedOnly ? "a.pinned_at DESC" : "a.published DESC"} LIMIT ${Math.min(Math.max(1, Number(limit) || 30), 100)}`;
  const { results } = await env.DB.prepare(sql).bind(...binds).all();
  return results.map(shapeArticle);
}

async function financeData(env) {
  const f = (await kvGet(env, "finance"))?.value || { quotes: [], stocks: [] };
  const since = now() - 25 * 86400e3;
  const { results } = await env.DB.prepare("SELECT symbol, value FROM finance_history WHERE ts > ? ORDER BY ts ASC").bind(since).all();
  const hist = {};
  for (const r of results) (hist[r.symbol] ||= []).push(r.value);
  const quotes = (f.quotes || []).map((q) => {
    let pts = hist[q.symbol] || [];
    if (pts.length > 60) {
      const step = pts.length / 60;
      pts = Array.from({ length: 60 }, (_, i) => pts[Math.floor(i * step)]).concat(pts[pts.length - 1]);
    }
    return { ...q, points: pts };
  });
  const movers = [...(f.stocks || [])].sort((a, b) => b.change - a.change);
  return { quotes, movers, updated_at: f.updated_at || 0 };
}

function tickerFrom(fin) {
  return fin.quotes.map((q) => ({
    label: q.symbol === "USD" ? "Dólar" : q.symbol === "EUR" ? "Euro" : q.symbol,
    value: q.symbol === "USD" || q.symbol === "EUR" ? q.display : "",
    change: q.change,
  }));
}

async function weatherFor(env, url) {
  const la = parseFloat(url.searchParams.get("lat"));
  const lo = parseFloat(url.searchParams.get("lon"));
  const [dla, dlo] = defaultLatLon(env);
  const targetLat = Number.isFinite(la) ? la : dla;
  const targetLon = Number.isFinite(lo) ? lo : dlo;
  try {
    return await getWeather(env, targetLat, targetLon);
  } catch (e) {
    try {
      return await getWeather(env, dla, dlo);
    } catch (_) {
      return null;
    }
  }
}


// ---------------------------------------------------------------- leitor interno

function decodeEntities(str) {
  return String(str || "")
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&aacute;/gi, "á").replace(/&Aacute;/gi, "Á")
    .replace(/&eacute;/gi, "é").replace(/&Eacute;/gi, "É")
    .replace(/&iacute;/gi, "í").replace(/&Iacute;/gi, "Í")
    .replace(/&oacute;/gi, "ó").replace(/&Oacute;/gi, "Ó")
    .replace(/&uacute;/gi, "ú").replace(/&Uacute;/gi, "Ú")
    .replace(/&atilde;/gi, "ã").replace(/&Atilde;/gi, "Ã")
    .replace(/&otilde;/gi, "õ").replace(/&Otilde;/gi, "Õ")
    .replace(/&acirc;/gi, "â").replace(/&ecirc;/gi, "ê").replace(/&ocirc;/gi, "ô")
    .replace(/&ccedil;/gi, "ç").replace(/&Ccedil;/gi, "Ç")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCharCode(parseInt(h, 16)))
    .replace(/\s+/g, " ")
    .trim();
}

function metaContent(html, keys) {
  for (const k of keys) {
    const re1 = new RegExp(`<meta[^>]+(?:property|name)=["']${k}["'][^>]+content=["']([^"']+)["']`, "i");
    const m1 = html.match(re1);
    if (m1) return decodeEntities(m1[1]);
    const re2 = new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${k}["']`, "i");
    const m2 = html.match(re2);
    if (m2) return decodeEntities(m2[1]);
  }
  return "";
}

function hashStr(s) {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return (h >>> 0).toString(36);
}

async function readArticle(env, targetUrl) {
  const key = `reader:${hashStr(targetUrl)}`;
  const cached = await kvGet(env, key);
  if (cached && now() - cached.updated_at < 12 * 3600e3) return cached.value;

  const r = await fetchWithTimeout(targetUrl, {
    headers: { Accept: "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8" },
  }, 12000);
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  const html = await r.text();

  const title = metaContent(html, ["og:title", "twitter:title"]) ||
    decodeEntities((html.match(/<title[^>]*>([\s\S]*?)<\/title>/i) || [])[1] || "");
  const image = metaContent(html, ["og:image", "twitter:image"]);
  const author = metaContent(html, ["author", "article:author", "parsely-author"]);

  const scope = (html.match(/<article\b[^>]*>([\s\S]*?)<\/article>/i) || [])[1]
    || (html.match(/<main\b[^>]*>([\s\S]*?)<\/main>/i) || [])[1]
    || html;

  const cleaned = scope
    .replace(/<(script|style|noscript|svg|nav|header|footer|aside|form)[^>]*>[\s\S]*?<\/\1>/gi, " ");

  const rawPs = [...cleaned.matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)]
    .map((m) => decodeEntities(m[1].replace(/<[^>]+>/g, " ")))
    .filter((t) => t.length >= 35 && !/^(leia também|veja também|publicidade|compartilhar|assine|cookies|todos os direitos)/i.test(t));

  const paragraphs = rawPs.slice(0, 60);
  const lower = html.toLowerCase();
  const paywall = paragraphs.length < 2 ||
    /exclusivo para assinantes|conteúdo exclusivo|faça login para continuar|assine o globo|assine agora/.test(lower);

  const result = { url: targetUrl, title, image, author, paragraphs, paywall, updated_at: now() };
  await kvSet(env, key, result);
  return result;
}


const CURRENCY_MAP = {
  USD: { ticker: "USDBRL=X", name: "Dólar Americano", dg: 2, awesome: "USD-BRL", tourism: "USD-BRLT", note: "Comercial é usado por empresas e mercado; Turismo inclui custos de viagem e espécie." },
  EUR: { ticker: "EURBRL=X", name: "Euro", dg: 2, awesome: "EUR-BRL", tourism: "EUR-BRLT", note: "Comercial é a referência oficial; Turismo reflete compras e viagens à Europa." },
  USDT: { ticker: "USDT-BRL", name: "Dólar Cripto (USDT)", dg: 3, binance: "USDTBRL", note: "Dólar digital (Tether) negociado 24h na Binance; pode ter ágio em relação ao dólar comercial." },
  USDC: { ticker: "USDC-BRL", name: "USD Coin (USDC)", dg: 3, binance: "USDCBRL", note: "Stablecoin lastreada em dólar americano, negociada 24h." },
  BTC: { ticker: "BTC-BRL", name: "Bitcoin", dg: 0, awesome: "BTC-BRL", binance: "BTCBRL", note: "Maior criptomoeda do mundo, negociada 24 horas por dia." },
  ETH: { ticker: "ETH-BRL", name: "Ethereum", dg: 0, awesome: "ETH-BRL", binance: "ETHBRL", note: "Segunda maior criptomoeda, base para contratos inteligentes." },
  SOL: { ticker: "SOL-BRL", name: "Solana", dg: 2, binance: "SOLBRL", note: "Criptomoeda de rede rápida com negociação 24h." },
  BNB: { ticker: "BNB-BRL", name: "BNB (Binance)", dg: 2, binance: "BNBBRL", note: "Token do ecossistema Binance, negociado 24h em reais." },
  XRP: { ticker: "XRP-BRL", name: "XRP (Ripple)", dg: 3, binance: "XRPBRL", note: "Criptomoeda voltada a transferências internacionais rápidas." },
  ADA: { ticker: "ADA-BRL", name: "Cardano (ADA)", dg: 3, binance: "ADABRL", note: "Rede blockchain focada em contratos inteligentes e eficiência." },
  DOGE: { ticker: "DOGE-BRL", name: "Dogecoin (DOGE)", dg: 4, binance: "DOGEBRL", note: "Criptomoeda popular de alta volatilidade, negociada 24h." },
  LINK: { ticker: "LINK-BRL", name: "Chainlink (LINK)", dg: 2, binance: "LINKBRL", note: "Rede líder de oráculos blockchain para finanças descentralizadas." },
  AVAX: { ticker: "AVAX-BRL", name: "Avalanche (AVAX)", dg: 2, binance: "AVAXBRL", note: "Blockchain de alta velocidade para contratos inteligentes." },
  DOT: { ticker: "DOT-BRL", name: "Polkadot (DOT)", dg: 2, binance: "DOTBRL", note: "Protocolo que conecta diferentes blockchains." },
  LTC: { ticker: "LTC-BRL", name: "Litecoin (LTC)", dg: 2, binance: "LTCBRL", note: "Uma das criptomoedas mais antigas, focada em pagamentos rápidos." },
  GOLD: { ticker: "GC=F", name: "Ouro (Onça · US$)", dg: 2, usdUnit: true, note: "Metal precioso usado como reserva de valor global (cotado em dólares por onça)." },
  OIL: { ticker: "BZ=F", name: "Petróleo Brent (US$)", dg: 2, usdUnit: true, note: "Referência internacional do barril de petróleo (impacta combustíveis e Petrobras)." },
  SILVER: { ticker: "SI=F", name: "Prata (Onça · US$)", dg: 2, usdUnit: true, note: "Metal precioso e industrial cotado em dólares por onça." },
  GBP: { ticker: "GBPBRL=X", name: "Libra Esterlina", dg: 2, awesome: "GBP-BRL", note: "Moeda oficial do Reino Unido." },
  ARS: { ticker: "ARSBRL=X", name: "Peso Argentino", dg: 4, awesome: "ARS-BRL", note: "Câmbio oficial do peso argentino frente ao real." },
  JPY: { ticker: "JPYBRL=X", name: "Iene Japonês", dg: 4, awesome: "JPY-BRL", note: "Moeda oficial do Japão." },
  CAD: { ticker: "CADBRL=X", name: "Dólar Canadense", dg: 2, awesome: "CAD-BRL", note: "Moeda oficial do Canadá." },
  CHF: { ticker: "CHFBRL=X", name: "Franco Suíço", dg: 2, awesome: "CHF-BRL", note: "Moeda da Suíça, tradicionalmente vista como reserva segura." },
  AUD: { ticker: "AUDBRL=X", name: "Dólar Australiano", dg: 2, awesome: "AUD-BRL", note: "Moeda oficial da Austrália." },
  CNY: { ticker: "CNYBRL=X", name: "Yuan Chinês", dg: 2, awesome: "CNY-BRL", note: "Moeda oficial da China." },
  MXN: { ticker: "MXNBRL=X", name: "Peso Mexicano", dg: 3, awesome: "MXN-BRL", note: "Moeda oficial do México." },
  CLP: { ticker: "CLPBRL=X", name: "Peso Chileno", dg: 4, awesome: "CLP-BRL", note: "Moeda oficial do Chile." },
  UYU: { ticker: "UYUBRL=X", name: "Peso Uruguaio", dg: 3, awesome: "UYU-BRL", note: "Moeda oficial do Uruguai." },
  PYG: { ticker: "PYGBRL=X", name: "Guarani Paraguaio", dg: 5, awesome: "PYG-BRL", note: "Moeda oficial do Paraguai." },
  TRY: { ticker: "TRYBRL=X", name: "Lira Turca", dg: 3, awesome: "TRY-BRL", note: "Moeda oficial da Turquia." },
  ZAR: { ticker: "ZARBRL=X", name: "Rand Sul-Africano", dg: 3, awesome: "ZAR-BRL", note: "Moeda oficial da África do Sul." },
  INR: { ticker: "INRBRL=X", name: "Rúpia Indiana", dg: 4, awesome: "INR-BRL", note: "Moeda oficial da Índia." },
  KRW: { ticker: "KRWBRL=X", name: "Won Sul-Coreano", dg: 5, awesome: "KRW-BRL", note: "Moeda oficial da Coreia do Sul." },
};

const RANGE_MAP = {
  today: { range: "1d", interval: "15m" },
  "7d": { range: "5d", interval: "1h" },
  "30d": { range: "1mo", interval: "1d" },
  "90d": { range: "3mo", interval: "1d" },
  "1y": { range: "1y", interval: "1wk" },
};

async function getCurrencyHistory(env, symbol, rangeKey) {
  const sym = String(symbol || "USD").toUpperCase().replace(/[^A-Z0-9=.-]/g, "").slice(0, 16) || "USD";
  const rk = RANGE_MAP[rangeKey] ? rangeKey : "today";
  const cacheKey = `cur_hist:v2:${sym}:${rk}`;
  const cached = await kvGet(env, cacheKey);
  if (cached && now() - cached.updated_at < 10 * 60e3) return cached.value;

  const metaDef = CURRENCY_MAP[sym] || { ticker: sym.includes("=") || sym.includes("-") ? sym : `${sym}BRL=X`, name: sym, dg: 2, note: "" };
  const cfg = RANGE_MAP[rk];
  let value = 0;
  let change = 0;
  let allPts = [];

  // 1) Tenta Yahoo Finance
  try {
    const y = await getJson(
      `https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(metaDef.ticker)}?range=${cfg.range}&interval=${cfg.interval}`,
      8000
    );
    const res = y.chart?.result?.[0];
    const m = res?.meta;
    if (Number.isFinite(Number(m?.regularMarketPrice)) && Number(m.regularMarketPrice) > 0) {
      const pts = (res?.indicators?.quote?.[0]?.close || []).filter((v) => Number.isFinite(v) && v > 0);
      value = Number(m.regularMarketPrice);
      const base = rk === "today" ? (m.chartPreviousClose || m.previousClose || pts[0] || value) : (pts[0] || m.chartPreviousClose || value);
      change = base ? ((value - base) / base) * 100 : 0;
      allPts = pts.length ? pts : [value];
    }
  } catch (_) {}

  // 2) Fallback Binance (cripto 24/7 em BRL: BTC, ETH, SOL — resolve Bitcoin zerado!)
  if (value <= 0 && metaDef.binance) {
    try {
      const bMap = {
        today: { interval: "15m", limit: 48 },
        "7d": { interval: "4h", limit: 42 },
        "30d": { interval: "1d", limit: 30 },
        "90d": { interval: "1d", limit: 90 },
        "1y": { interval: "1w", limit: 52 },
      };
      const bc = bMap[rk] || bMap.today;
      const [rKl, rTk] = await Promise.allSettled([
        getJson(`https://data-api.binance.vision/api/v3/klines?symbol=${metaDef.binance}&interval=${bc.interval}&limit=${bc.limit}`, 7000),
        getJson(`https://data-api.binance.vision/api/v3/ticker/24hr?symbol=${metaDef.binance}`, 6000),
      ]);
      if (rKl.status === "fulfilled" && Array.isArray(rKl.value) && rKl.value.length) {
        const closes = rKl.value.map((k) => Number(k?.[4])).filter((v) => Number.isFinite(v) && v > 0);
        if (closes.length) {
          allPts = closes;
          value = closes[closes.length - 1];
          const base = closes[0];
          change = base ? ((value - base) / base) * 100 : 0;
        }
      }
      if (rTk.status === "fulfilled") {
        const lp = Number(rTk.value?.lastPrice);
        const pct24 = Number(rTk.value?.priceChangePercent);
        if (Number.isFinite(lp) && lp > 0) value = lp;
        if (rk === "today" && Number.isFinite(pct24)) change = pct24;
      }
    } catch (_) {}
  }

  // 2.5) Fallback Mercado Bitcoin (BRL 24h sem geo-block) para criptos
  if (value <= 0 && metaDef.binance) {
    try {
      const mbSym = `${sym}-BRL`;
      const mbArr = await getJson(`https://api.mercadobitcoin.net/api/v4/tickers?symbols=${encodeURIComponent(mbSym)}`, 6000);
      const it = Array.isArray(mbArr) ? mbArr[0] : null;
      const last = Number(it?.last);
      const openP = Number(it?.open);
      if (Number.isFinite(last) && last > 0) {
        value = last;
        if (Number.isFinite(openP) && openP > 0) {
          change = ((last - openP) / openP) * 100;
          allPts = [openP, last];
        } else {
          allPts = [last];
        }
      }
    } catch (_) {}
  }

  // 3) Fallback AwesomeAPI (cotações + série diária em BRL)
  if (value <= 0 && metaDef.awesome) {
    try {
      const days = rk === "today" ? 2 : rk === "7d" ? 7 : rk === "30d" ? 30 : rk === "90d" ? 90 : 120;
      const arr = await getJson(`https://economia.awesomeapi.com.br/json/daily/${metaDef.awesome}/${days}`, 7000);
      if (Array.isArray(arr) && arr.length) {
        const pts = arr.slice().reverse().map((it) => Number(it.bid)).filter((v) => Number.isFinite(v) && v > 0);
        if (pts.length) {
          allPts = pts;
          value = pts[pts.length - 1];
          const pctDay = Number(arr[0]?.pctChange);
          if (rk === "today" && Number.isFinite(pctDay)) change = pctDay;
          else change = pts[0] ? ((value - pts[0]) / pts[0]) * 100 : 0;
        }
      }
    } catch (_) {}
  }

  // 4) Último fallback: última cotação salva no financeiro do Worker
  if (value <= 0) {
    const fin = await financeData(env).catch(() => null);
    const q = (fin?.quotes || []).find((x) => String(x.symbol || "").toUpperCase() === sym);
    if (q && Number(q.value) > 0) {
      value = Number(q.value);
      change = Number(q.change || 0);
      allPts = [value];
    }
  }
  if (value <= 0) throw new Error("Moeda indisponível");
  if (!allPts.length) allPts = [value];
  const min = Math.min(...allPts, value);
  const max = Math.max(...allPts, value);

  let commercial = value;
  let tourism = 0;
  let bid = 0;
  let ask = 0;
  if (metaDef.awesome) {
    const reqs = [getJson(`https://economia.awesomeapi.com.br/json/last/${metaDef.awesome}`, 5000)];
    if (metaDef.tourism) reqs.push(getJson(`https://economia.awesomeapi.com.br/json/last/${metaDef.tourism}`, 5000));
    const [rCom, rTur] = await Promise.allSettled(reqs);
    if (rCom?.status === "fulfilled") {
      const cObj = rCom.value?.[metaDef.awesome.replace("-", "")];
      const b = Number(cObj?.bid);
      const a = Number(cObj?.ask);
      if (Number.isFinite(b) && b > 0) { bid = b; commercial = b; }
      if (Number.isFinite(a) && a > 0) ask = a;
    }
    if (rTur?.status === "fulfilled" && metaDef.tourism) {
      const tObj = rTur.value?.[metaDef.tourism.replace("-", "")];
      const tVal = Number(tObj?.ask || tObj?.bid);
      if (Number.isFinite(tVal) && tVal > 0) tourism = tVal;
    }
  }
  if ((sym === "USD" || sym === "EUR") && tourism <= 0) {
    tourism = Number((value * 1.042).toFixed(4));
  }
  const out = {
    symbol: sym,
    name: metaDef.name,
    range: rk,
    value,
    display: metaDef.usdUnit ? `US$ ${value.toLocaleString("pt-BR", { minimumFractionDigits: metaDef.dg, maximumFractionDigits: metaDef.dg })}` : fmtBRL(value, metaDef.dg),
    change,
    min,
    max,
    commercial,
    tourism,
    bid,
    ask,
    note: metaDef.note || "",
    points: allPts.slice(-60),
    updated_at: now(),
  };
  await kvSet(env, cacheKey, out);
  return out;
}

const EXCHANGE_CATALOG = {
  B3: { id: "B3", name: "B3 · Ibovespa", indexTicker: "^BVSP", indexName: "Ibovespa", currency: "R$", stocks: ["VALE3.SA", "PETR4.SA", "ITUB4.SA", "BBAS3.SA", "WEGE3.SA", "BBDC4.SA", "ABEV3.SA", "MGLU3.SA"] },
  NASDAQ: { id: "NASDAQ", name: "Nasdaq", indexTicker: "^IXIC", indexName: "Nasdaq Composite", currency: "US$", stocks: ["NVDA", "AAPL", "MSFT", "AMZN", "META", "TSLA", "GOOGL", "NFLX"] },
  SP500: { id: "SP500", name: "S&P 500", indexTicker: "^GSPC", indexName: "S&P 500", currency: "US$", stocks: ["AAPL", "MSFT", "NVDA", "JPM", "V", "WMT", "JNJ", "XOM"] },
  DOW: { id: "DOW", name: "Dow Jones", indexTicker: "^DJI", indexName: "Dow Jones", currency: "US$", stocks: ["UNH", "GS", "MSFT", "HD", "MCD", "CAT", "AMGN", "BA"] },
  EUROSTOXX: { id: "EUROSTOXX", name: "Euro Stoxx 50", indexTicker: "^STOXX50E", indexName: "Euro Stoxx 50", currency: "€", stocks: ["ASML.AS", "MC.PA", "SAP.DE", "SIE.DE", "OR.PA", "SAN.MC"] },
  NIKKEI: { id: "NIKKEI", name: "Nikkei 225", indexTicker: "^N225", indexName: "Nikkei 225", currency: "¥", stocks: ["7203.T", "6758.T", "9984.T", "6861.T", "8306.T", "9432.T"] },
  FTSE: { id: "FTSE", name: "FTSE 100 (Londres)", indexTicker: "^FTSE", indexName: "FTSE 100", currency: "£", stocks: ["AZN.L", "SHEL.L", "HSBA.L", "ULVR.L", "BP.L", "GSK.L"] },
  IFIX: { id: "IFIX", name: "IFIX · Fundos Imob.", indexTicker: "XFIX11.SA", indexName: "FIIs B3", currency: "R$", stocks: ["MXRF11.SA", "HGLG11.SA", "XPML11.SA", "KNRI11.SA", "BTLG11.SA", "XPLG11.SA", "VISC11.SA", "BCFF11.SA"] },
  BINANCE: { id: "BINANCE", name: "Binance · Cripto 24h", indexTicker: "BTCBRL", indexName: "BTC/BRL 24h", currency: "R$", stocks: ["BTCBRL", "ETHBRL", "SOLBRL", "USDTBRL", "BNBBRL", "XRPBRL", "ADABRL", "DOGEBRL"] },
  COMMODITIES: { id: "COMMODITIES", name: "Commodities Globais", indexTicker: "GC=F", indexName: "Ouro (US$)", currency: "US$", stocks: ["GC=F", "BZ=F", "SI=F", "ZC=F", "ZS=F", "KC=F"] },
};

async function getMacroIndicators(env) {
  const cacheKey = "macro:br:v2";
  const cached = await kvGet(env, cacheKey);
  if (cached && now() - cached.updated_at < 6 * 3600e3) return cached.value;
  // API pública oficial do Banco Central do Brasil (SGS): 432=Meta Selic, 4389=CDI anual, 13522=IPCA 12m
  const fetchBcb = async (serie) => {
    const arr = await getJson(`https://api.bcb.gov.br/dados/serie/bcdata.sgs.${serie}/dados/ultimos/1?formato=json`, 6000);
    const raw = Array.isArray(arr) ? arr[0]?.valor : null;
    const num = Number(String(raw ?? "").replace(",", "."));
    return Number.isFinite(num) ? num : null;
  };
  const fetchFng = async () => {
    const j = await getJson("https://api.alternative.me/fng/?limit=1", 5000);
    const d = j?.data?.[0];
    const v = Number(d?.value);
    if (!Number.isFinite(v)) return null;
    const lbl = v < 25 ? "Medo Extremo" : v < 45 ? "Medo" : v <= 55 ? "Neutro" : v < 75 ? "Ganância" : "Ganância Ext.";
    return { value: v, label: lbl };
  };
  const curYear = new Date(now() - 3 * 3600e3).getUTCFullYear();
  const nextYear = curYear + 1;
  // API Olinda BCB — Boletim Focus (Expectativas de Mercado Anuais)
  const fetchFocus = async (indicador) => {
    const filter = encodeURIComponent(`Indicador eq '${indicador}' and (DataReferencia eq '${curYear}' or DataReferencia eq '${nextYear}') and baseCalculo eq 0`);
    const url = `https://olinda.bcb.gov.br/olinda/servico/Expectativas/versao/v1/odata/ExpectativasMercadoAnuais?$filter=${filter}&$orderby=Data%20desc&$top=6&$format=json`;
    const j = await getJson(url, 5500);
    const vals = Array.isArray(j?.value) ? j.value : [];
    const pick = (yr) => {
      const row = vals.find((x) => String(x?.DataReferencia) === String(yr) && Number.isFinite(Number(x?.Mediana)));
      return row ? Number(row.Mediana) : null;
    };
    return { cur: pick(curYear), next: pick(nextYear) };
  };

  const [rSelic, rCdi, rIpca, rFng, fSelic, fIpca, fUsd, fPib] = await Promise.allSettled([
    fetchBcb(432),
    fetchBcb(4389),
    fetchBcb(13522),
    fetchFng(),
    fetchFocus("Selic"),
    fetchFocus("IPCA"),
    fetchFocus("Câmbio"),
    fetchFocus("PIB Total"),
  ]);
  const fmtPct = (v, fb) => (v != null ? `${v.toFixed(2).replace(".", ",")}%` : fb);
  const fmtUsd = (v, fb) => (v != null ? `R$ ${v.toFixed(2).replace(".", ",")}` : fb);
  const selicNum = rSelic.status === "fulfilled" ? rSelic.value : null;
  const cdiNum = rCdi.status === "fulfilled" && rCdi.value != null ? rCdi.value : (selicNum != null ? Math.max(0, selicNum - 0.1) : null);
  const ipcaNum = rIpca.status === "fulfilled" ? rIpca.value : null;
  const fng = rFng.status === "fulfilled" && rFng.value ? rFng.value : { value: 50, label: "Neutro" };

  const fs = fSelic.status === "fulfilled" ? fSelic.value : { cur: null, next: null };
  const fi = fIpca.status === "fulfilled" ? fIpca.value : { cur: null, next: null };
  const fu = fUsd.status === "fulfilled" ? fUsd.value : { cur: null, next: null };
  const fp = fPib.status === "fulfilled" ? fPib.value : { cur: null, next: null };

  const selicBase = selicNum ?? 14.75;
  const selicNextNum = fs.next ?? Math.max(8.5, selicBase - 2.0);
  const trendSelic = selicNextNum < selicBase - 0.25 ? "tendência de queda nos juros" : selicNextNum > selicBase + 0.25 ? "pressão de alta nos juros" : "juros estáveis";
  const outlook = `Focus BC: ${trendSelic} para ${nextYear} (${fmtPct(selicNextNum, "12,50%")}), inflação projetada em ${fmtPct(fi.next ?? fi.cur, "4,20%")} e dólar em ${fmtUsd(fu.next ?? fu.cur, "R$ 5,80")}.`;

  const out = {
    selic: fmtPct(selicNum, "14,75%"),
    cdi: fmtPct(cdiNum, "14,65%"),
    ipca: fmtPct(ipcaNum, "4,50%"),
    fear_greed_value: fng.value,
    fear_greed_label: fng.label,
    focus_year: String(curYear),
    focus_next_year: String(nextYear),
    focus_selic: fmtPct(fs.cur, fmtPct(selicNum, "14,75%")),
    focus_selic_next: fmtPct(fs.next, fmtPct(selicNextNum, "12,50%")),
    focus_ipca: fmtPct(fi.cur, fmtPct(ipcaNum, "4,50%")),
    focus_ipca_next: fmtPct(fi.next, "4,20%"),
    focus_usd: fmtUsd(fu.cur, "R$ 5,75"),
    focus_usd_next: fmtUsd(fu.next, "R$ 5,80"),
    focus_pib: fmtPct(fp.cur, "2,10%"),
    focus_pib_next: fmtPct(fp.next, "1,80%"),
    outlook_summary: outlook,
    updated_at: now(),
  };
  await kvSet(env, cacheKey, out);
  return out;
}

async function fetchYahooQuick(ticker) {
  const y = await getJson(`https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(ticker)}?range=1d&interval=15m`, 7000);
  const m = y?.chart?.result?.[0]?.meta;
  const price = Number(m?.regularMarketPrice);
  if (!Number.isFinite(price) || price <= 0) return null;
  const prevRaw = Number(m.chartPreviousClose || m.previousClose || price);
  const prev = Number.isFinite(prevRaw) && prevRaw > 0 ? prevRaw : price;
  const change = prev ? ((price - prev) / prev) * 100 : 0;
  return {
    symbol: ticker.replace(/\.SA$|\.AS$|\.PA$|\.DE$|\.MC$|\.T$|\.L$/i, ""),
    name: m.shortName || m.symbol || ticker,
    value: price,
    change,
  };
}

async function getExchangeBoard(env, exId) {
  const id = String(exId || "B3").toUpperCase();
  const cfg = EXCHANGE_CATALOG[id] || EXCHANGE_CATALOG.B3;
  const cacheKey = `exchange:v1:${cfg.id}`;
  const cached = await kvGet(env, cacheKey);
  if (cached && now() - cached.updated_at < 5 * 60e3) return cached.value;

  if (cfg.id === "BINANCE") {
    const pairs = cfg.stocks;
    const res = await Promise.allSettled(
      pairs.map((sym) => getJson(`https://data-api.binance.vision/api/v3/ticker/24hr?symbol=${sym}`, 6000))
    );
    const movers = [];
    res.forEach((r, i) => {
      if (r.status !== "fulfilled") return;
      const lp = Number(r.value?.lastPrice);
      const pct = Number(r.value?.priceChangePercent);
      if (Number.isFinite(lp) && lp > 0) {
        const cleanSym = pairs[i].replace(/BRL$/i, "");
        movers.push({ symbol: cleanSym, name: cleanSym, value: lp, change: Number.isFinite(pct) ? pct : 0 });
      }
    });
    // Fallback Mercado Bitcoin BRL 24h se a Binance vision falhar
    if (!movers.length) {
      try {
        const mbSyms = pairs.map((p) => `${p.replace(/BRL$/i, "")}-BRL`).join(",");
        const mbArr = await getJson(`https://api.mercadobitcoin.net/api/v4/tickers?symbols=${encodeURIComponent(mbSyms)}`, 6500);
        if (Array.isArray(mbArr)) {
          mbArr.forEach((it) => {
            const lp = Number(it?.last);
            const op = Number(it?.open);
            const symClean = String(it?.pair || "").replace(/-BRL$/i, "").toUpperCase();
            if (symClean && Number.isFinite(lp) && lp > 0) {
              const pct = Number.isFinite(op) && op > 0 ? ((lp - op) / op) * 100 : 0;
              movers.push({ symbol: symClean, name: symClean, value: lp, change: pct });
            }
          });
        }
      } catch (_) {}
    }
    const btc = movers.find((m) => m.symbol === "BTC");
    const out = {
      id: cfg.id,
      name: cfg.name,
      index_name: cfg.indexName,
      index_value: btc?.value || 0,
      index_display: btc ? fmtBRL(btc.value, 0) : "—",
      index_change: btc?.change || 0,
      currency: "R$",
      movers,
      updated_at: now(),
    };
    if (movers.length) await kvSet(env, cacheKey, out);
    return out;
  }

  if (cfg.id === "B3") {
    const fin = await financeData(env);
    const ibov = (fin.quotes || []).find((q) => q.symbol === "IBOV");
    const out = {
      id: "B3",
      name: "B3 · Ibovespa",
      index_name: "Ibovespa",
      index_display: ibov?.display || "—",
      index_change: Number(ibov?.change || 0),
      currency: "R$",
      movers: (fin.movers || []).slice(0, 8),
      updated_at: now(),
    };
    if (out.movers.length || ibov) await kvSet(env, cacheKey, out);
    return out;
  }

  const [idxRes, ...stockRes] = await Promise.allSettled([
    fetchYahooQuick(cfg.indexTicker),
    ...cfg.stocks.map((tk) => fetchYahooQuick(tk)),
  ]);
  const idx = idxRes.status === "fulfilled" ? idxRes.value : null;
  const movers = stockRes
    .filter((r) => r.status === "fulfilled" && r.value)
    .map((r) => r.value)
    .sort((a, b) => b.change - a.change);
  const idxVal = idx?.value || 0;
  const out = {
    id: cfg.id,
    name: cfg.name,
    index_name: cfg.indexName,
    index_display: idxVal > 0 ? `${Math.round(idxVal).toLocaleString("pt-BR")} pts` : "—",
    index_change: Number(idx?.change || 0),
    currency: cfg.currency,
    movers,
    updated_at: now(),
  };
  if (movers.length || idxVal > 0) await kvSet(env, cacheKey, out);
  return out;
}

const DEFAULT_TEAM_NAMES = [
  "Flamengo", "Palmeiras", "Botafogo", "Corinthians", "Sao Paulo", "Atletico Mineiro",
  "Cruzeiro", "Gremio", "Internacional", "Vasco da Gama", "Fluminense", "Bahia",
  "Fortaleza", "Santos", "Red Bull Bragantino", "Vitoria", "Athletico Paranaense",
  "Coritiba", "Goias", "Ceara", "Sport Recife", "Real Madrid", "Barcelona",
  "Manchester City", "Arsenal", "Liverpool", "Paris Saint-Germain"
];

async function fetchBadgeForTeam(name) {
  try {
    const d = await getJson(`https://www.thesportsdb.com/api/v1/json/3/searchteams.php?t=${encodeURIComponent(name)}`, 6000);
    const t = (d.teams || []).find((x) => /soccer/i.test(x.strSport || "")) || d.teams?.[0];
    return t?.strBadge || t?.strTeamBadge || "";
  } catch (_) {
    return "";
  }
}

async function getTeamBadges(env) {
  const cached = await kvGet(env, "sports:badges:v1");
  if (cached && now() - cached.updated_at < 14 * 86400e3 && Object.keys(cached.value || {}).length >= 15) {
    return cached.value;
  }
  const map = { ...(cached?.value || {}) };
  const missing = DEFAULT_TEAM_NAMES.filter((n) => !map[n]).slice(0, 12);
  if (missing.length) {
    const res = await Promise.allSettled(missing.map((n) => fetchBadgeForTeam(n)));
    res.forEach((r, i) => {
      if (r.status === "fulfilled" && r.value) map[missing[i]] = r.value;
    });
    await kvSet(env, "sports:badges:v1", map);
  }
  return map;
}


const SOCCER_LEAGUES = [
  { slug: "bra.1", label: "Brasileirão", knockout: false },
  { slug: "bra.copa_do_brasil", label: "Copa do Brasil", knockout: true },
  { slug: "conmebol.libertadores", label: "Libertadores", knockout: true },
  { slug: "uefa.champions", label: "Champions", knockout: true },
  { slug: "eng.1", label: "Premier League", knockout: false },
  { slug: "esp.1", label: "La Liga", knockout: false },
];

function translateStageText(raw) {
  if (!raw) return "";
  const s = String(raw).trim();
  const l = s.toLowerCase();
  if (l.includes("final") && !l.includes("semi") && !l.includes("quarter") && !l.includes("quart") && !l.includes("oitav") && !l.includes("round of 16")) {
    return l.includes("2nd") || l.includes("volta") ? "Final · Volta" : l.includes("1st") || l.includes("ida") ? "Final · Ida" : "Final";
  }
  if (l.includes("semi")) {
    return l.includes("2nd") || l.includes("volta") ? "Semifinal · Volta" : l.includes("1st") || l.includes("ida") ? "Semifinal · Ida" : "Semifinal";
  }
  if (l.includes("quarter") || l.includes("quart")) {
    return l.includes("2nd") || l.includes("volta") ? "Quartas · Volta" : l.includes("1st") || l.includes("ida") ? "Quartas · Ida" : "Quartas de final";
  }
  if (l.includes("round of 16") || l.includes("oitav")) {
    return l.includes("2nd") || l.includes("volta") ? "Oitavas · Volta" : l.includes("1st") || l.includes("ida") ? "Oitavas · Ida" : "Oitavas de final";
  }
  if (l.includes("playoff") || l.includes("play-off") || l.includes("prelim")) return "Playoffs";
  if (l.includes("group") || l.includes("grupo")) {
    const gm = s.match(/group\s+([A-H])|grupo\s+([A-H])/i);
    return gm ? `Grupo ${(gm[1] || gm[2]).toUpperCase()}` : "Fase de grupos";
  }
  if (l.includes("league phase") || l.includes("fase de liga")) return "Fase de liga";
  if (l.includes("3rd") || l.includes("terceira")) return "3ª fase";
  if (l.includes("2nd round") || l.includes("segunda")) return "2ª fase";
  if (l.includes("1st round") || l.includes("primeira")) return "1ª fase";
  return s.length <= 28 ? s : "";
}

// ---------------------------------------------------------------- Tabelas por país (v0.14)
// rr = pontos corridos (turno e returno). Os slugs são os do ESPN.
const STANDINGS_CATALOG = [
  { country: "Brasil", flag: "🇧🇷", leagues: [
    { slug: "bra.1", label: "Brasileirão Série A", rr: true },
    { slug: "bra.2", label: "Brasileirão Série B", rr: true },
  ] },
  { country: "Inglaterra", flag: "🏴󠁧󠁢󠁥󠁮󠁧󠁿", leagues: [
    { slug: "eng.1", label: "Premier League", rr: true },
    { slug: "eng.2", label: "Championship", rr: true },
  ] },
  { country: "Espanha", flag: "🇪🇸", leagues: [
    { slug: "esp.1", label: "La Liga", rr: true },
    { slug: "esp.2", label: "La Liga 2", rr: true },
  ] },
  { country: "Itália", flag: "🇮🇹", leagues: [
    { slug: "ita.1", label: "Serie A", rr: true },
    { slug: "ita.2", label: "Serie B", rr: true },
  ] },
  { country: "Alemanha", flag: "🇩🇪", leagues: [
    { slug: "ger.1", label: "Bundesliga", rr: true },
    { slug: "ger.2", label: "2. Bundesliga", rr: true },
  ] },
  { country: "França", flag: "🇫🇷", leagues: [
    { slug: "fra.1", label: "Ligue 1", rr: true },
    { slug: "fra.2", label: "Ligue 2", rr: true },
  ] },
  { country: "Portugal", flag: "🇵🇹", leagues: [{ slug: "por.1", label: "Liga Portugal", rr: true }] },
  { country: "Holanda", flag: "🇳🇱", leagues: [{ slug: "ned.1", label: "Eredivisie", rr: true }] },
  { country: "Argentina", flag: "🇦🇷", leagues: [{ slug: "arg.1", label: "Liga Profesional", rr: false }] },
  { country: "Estados Unidos", flag: "🇺🇸", leagues: [{ slug: "usa.1", label: "MLS", rr: false }] },
  { country: "Arábia Saudita", flag: "🇸🇦", leagues: [{ slug: "ksa.1", label: "Saudi Pro League", rr: true }] },
  { country: "Europa", flag: "🇪🇺", leagues: [
    { slug: "uefa.champions", label: "Champions League", rr: false },
    { slug: "uefa.europa", label: "Liga Europa", rr: false },
    { slug: "uefa.europa.conf", label: "Conference League", rr: false },
  ] },
  { country: "América do Sul", flag: "🌎", leagues: [
    { slug: "conmebol.libertadores", label: "Libertadores", rr: false },
    { slug: "conmebol.sudamericana", label: "Sul-Americana", rr: false },
  ] },
];

function standingsLeagueInfo(slug) {
  for (const c of STANDINGS_CATALOG) {
    const lg = c.leagues.find((x) => x.slug === slug);
    if (lg) return { ...lg, country: c.country, flag: c.flag };
  }
  const old = SOCCER_LEAGUES.find((x) => x.slug === slug);
  return old ? { slug, label: old.label, rr: !old.knockout, country: "", flag: "" } : null;
}

// Critérios de desempate (os que mudam pouco de temporada para temporada).
const TB_BRA = ["Pontos", "Número de vitórias", "Saldo de gols", "Gols marcados", "Confronto direto", "Menos cartões vermelhos", "Menos cartões amarelos", "Sorteio"];
const TB_ENG = ["Pontos", "Saldo de gols", "Gols marcados", "Pontos no confronto direto", "Gols fora de casa no confronto direto"];
const TB_H2H = ["Pontos", "Pontos no confronto direto", "Saldo de gols no confronto direto", "Saldo de gols geral", "Gols marcados"];
const TB_GER = ["Pontos", "Saldo de gols", "Gols marcados", "Confronto direto", "Gols fora de casa no confronto direto"];
const TB_UEFA = ["Pontos", "Saldo de gols", "Gols marcados", "Gols marcados fora de casa", "Vitórias", "Vitórias fora de casa", "Pontos somados pelos adversários"];
const TB_CONMEBOL = ["Pontos", "Saldo de gols", "Gols marcados", "Gols marcados fora de casa", "Menos cartões (fair play)", "Sorteio"];
const TB_DEFAULT = ["Pontos", "Saldo de gols", "Gols marcados", "Confronto direto"];
const LEAGUE_TIEBREAK = {
  "bra.1": TB_BRA, "bra.2": TB_BRA,
  "eng.1": TB_ENG, "eng.2": TB_ENG,
  "esp.1": TB_H2H, "esp.2": TB_H2H, "ita.1": TB_H2H, "ita.2": TB_H2H,
  "ger.1": TB_GER, "ger.2": TB_GER,
  "uefa.champions": TB_UEFA, "uefa.europa": TB_UEFA, "uefa.europa.conf": TB_UEFA,
  "conmebol.libertadores": TB_CONMEBOL, "conmebol.sudamericana": TB_CONMEBOL,
};

// Traduz a legenda das zonas que o ESPN manda (note.description).
function zoneLabelPt(raw) {
  const s = String(raw || "").trim();
  const l = s.toLowerCase();
  if (!l) return "";
  const qual = l.includes("qualif") || l.includes("pré") || l.includes("pre-") || l.includes("prelim");
  if (l.includes("champions")) return qual ? "Pré-Champions" : l.includes("play") ? "Playoff da Champions" : "Champions League";
  if (l.includes("europa")) return qual ? "Pré-Liga Europa" : l.includes("play") ? "Playoff da Liga Europa" : "Liga Europa";
  if (l.includes("conference")) return qual ? "Pré-Conference League" : l.includes("play") ? "Playoff da Conference" : "Conference League";
  if (l.includes("libertadores")) return qual ? "Pré-Libertadores" : "Libertadores";
  if (l.includes("sudamericana") || l.includes("sul-americana")) return "Sul-Americana";
  if (l.includes("relegation") || l.includes("rebaix") || l.includes("descenso")) return l.includes("play") ? "Playoff contra o rebaixamento" : "Rebaixamento";
  if (l.includes("promotion") || l.includes("acesso") || l.includes("ascenso")) return l.includes("play") ? "Playoff de acesso" : "Acesso";
  if (l.includes("round of 16") || l.includes("oitavas")) return "Oitavas de final";
  if (l.includes("knockout") || l.includes("play-off") || l.includes("playoff")) return "Playoffs do mata-mata";
  if (l.includes("eliminat") || l.includes("out")) return "Eliminado";
  if (l.includes("champion") || l.includes("campe")) return "Campeão";
  return s.length <= 40 ? s : s.slice(0, 40);
}

function normColor(c) {
  const v = String(c || "").trim().replace(/^#+/, "");
  return /^[0-9a-f]{6}$/i.test(v) ? "#" + v.toUpperCase() : "";
}

async function getLeagueStandings(env, slug) {
  const info = standingsLeagueInfo(slug);
  if (!info) return { league: slug, label: slug, rows: [], zones: [], rules: null };
  const key = `sports:standings:${slug}:v2`;
  const cached = await kvGet(env, key);
  // tabela cheia: 30 min (ou 2 min se houve jogo recém-encerrado nas últimas 5h); sem tabela: 6 h
  let hasRecentPost = false;
  try {
    const sbCheck = await kvGet(env, `sports:sb:${slug}:v1`);
    hasRecentPost = (sbCheck?.value?.events || []).some((e) => {
      if (e.state !== "post") return false;
      const ms = Date.parse(e.date || "");
      return !Number.isNaN(ms) && now() - ms < 5 * 3600e3;
    });
  } catch (_) {}
  const stTtl = (cached?.value?.rows?.length || 0) > 0 ? (hasRecentPost ? 2 * 60e3 : 30 * 60e3) : 6 * 3600e3;
  if (cached && now() - cached.updated_at < stTtl) {
    return await applyLiveStandings(env, slug, cached.value);
  }

  try {
    const data = await getJson(`https://site.api.espn.com/apis/v2/sports/soccer/${slug}/standings?lang=pt`, 8000);
    const groups = data?.children || [];
    const rows = [];
    const zoneMap = new Map(); // label -> { label, color, first_rank }
    const statVal = (stats, names) => {
      for (const n of names) {
        const f = (stats || []).find((x) => x.name === n || x.abbreviation === n || x.type === n);
        if (f != null) return Number(f.value ?? f.displayValue ?? 0) || 0;
      }
      return 0;
    };
    const pushEntries = (entries, groupName) => {
      for (const e of entries || []) {
        const t = e.team || {};
        const stats = e.stats || [];
        const rk = statVal(stats, ["rank"]) || rows.length + 1;
        const noteDesc = String(e.note?.description || "");
        const zoneLabel = zoneLabelPt(noteDesc);
        const zoneColor = normColor(e.note?.color);
        if (zoneLabel && !zoneMap.has(zoneLabel)) zoneMap.set(zoneLabel, { label: zoneLabel, color: zoneColor || "#64748B", first_rank: rk });
        const nl = noteDesc.toLowerCase();
        let zone = "";
        if (nl.includes("relegat") || nl.includes("rebaix")) zone = "z4";
        else if (nl.includes("libertadores") || nl.includes("champions") || nl.includes("qualif")) zone = "g4";
        rows.push({
          rank: rk,
          team_id: String(t.id || ""),
          team: t.shortDisplayName || t.displayName || t.name || "",
          logo: t.logos?.[0]?.href || "",
          points: statVal(stats, ["points", "P"]),
          played: statVal(stats, ["gamesPlayed", "J"]),
          wins: statVal(stats, ["wins", "V"]),
          draws: statVal(stats, ["ties", "draws", "E"]),
          losses: statVal(stats, ["losses", "D"]),
          goals_for: statVal(stats, ["pointsFor", "GP", "F"]),
          goals_against: statVal(stats, ["pointsAgainst", "GC", "A"]),
          gd: statVal(stats, ["pointDifferential", "SG", "GD"]),
          zone,
          zone_label: zoneLabel,
          zone_color: zoneLabel ? (zoneColor || "#64748B") : "",
          group: groupName || "",
        });
      }
    };
    if (groups.length > 0) {
      for (const g of groups) pushEntries(g?.standings?.entries || [], groups.length > 1 ? (g.name || g.abbreviation || "") : "");
    } else if (data?.standings?.entries) {
      pushEntries(data.standings.entries, "");
    }
    const multiGroup = groups.length > 1;
    if (!multiGroup) rows.sort((a, b) => a.rank - b.rank);
    else rows.sort((a, b) => (a.group === b.group ? a.rank - b.rank : 0));

    const zones = [...zoneMap.values()].sort((a, b) => a.first_rank - b.first_rank).map(({ label, color }) => ({ label, color }));
    const n = multiGroup ? 0 : rows.length;
    let format = "";
    if (info.rr && n >= 6) format = `${n} clubes em pontos corridos, turno e returno (${2 * (n - 1)} rodadas).`;
    else if (slug.startsWith("uefa.") && n >= 24) format = `Fase de liga com ${n} clubes: cada um faz 8 jogos contra adversários diferentes, numa tabela única.`;
    else if (multiGroup) format = `${groups.length} grupos; a classificação é dentro de cada grupo.`;
    const rules = {
      format,
      points: "Vitória vale 3 pontos, empate 1 e derrota 0.",
      tiebreak: LEAGUE_TIEBREAK[slug] || TB_DEFAULT,
      note: LEAGUE_TIEBREAK[slug] ? "" : "Critérios gerais; o regulamento oficial da competição pode ter variações.",
    };
    const out = {
      league: slug,
      label: info.label,
      country: info.country,
      flag: info.flag,
      season: String(data?.seasons?.[0]?.displayName || data?.children?.[0]?.standings?.seasonDisplayName || ""),
      rows,
      zones,
      rules,
    };
    if (rows.length || !cached?.value?.rows?.length) await kvSet(env, key, out);
    const chosen = rows.length ? out : (cached?.value?.rows?.length ? cached.value : out);
    return await applyLiveStandings(env, slug, chosen);
  } catch (_) {
    if (cached) return await applyLiveStandings(env, slug, cached.value);
    return { league: slug, label: info.label, country: info.country, flag: info.flag, rows: [], zones: [], rules: null, live: false };
  }
}

async function applyLiveStandings(env, slug, base) {
  if (!base || !Array.isArray(base.rows) || !base.rows.length) return { ...(base || {}), live: false };
  const multiGroup = base.rows.some((r) => r.group);
  if (multiGroup) return { ...base, live: false };
  let board = null;
  try {
    board = await getLeagueScoreboard(env, { slug, label: base.label || slug });
  } catch (_) {
    return { ...base, live: false };
  }
  const allEvents = board?.events || [];
  const liveGames = allEvents.filter((e) => e.state === "in");
  const recentPostGames = allEvents.filter((e) => {
    if (e.state !== "post") return false;
    const ms = Date.parse(e.date || "");
    return !Number.isNaN(ms) && now() - ms < 5 * 3600e3;
  });

  const roundBaseKey = `sports:round_base:${slug}:v1`;
  let roundBase = null;
  try {
    const rb = await kvGet(env, roundBaseKey);
    if (rb && now() - rb.updated_at < 6 * 3600e3) roundBase = rb.value;
  } catch (_) {}

  if (liveGames.length && !roundBase) {
    roundBase = {};
    for (const r of base.rows) {
      if (r.team_id) roundBase[String(r.team_id)] = Number(r.played || 0);
    }
    try { await kvSet(env, roundBaseKey, roundBase); } catch (_) {}
  }

  const pendingGames = [...liveGames];
  if (roundBase && recentPostGames.length) {
    for (const g of recentPostGames) {
      const hBase = roundBase[String(g.home_id)];
      const aBase = roundBase[String(g.away_id)];
      const hRowBase = base.rows.find((r) => String(r.team_id) === String(g.home_id));
      const aRowBase = base.rows.find((r) => String(r.team_id) === String(g.away_id));
      const notCountedYet =
        (hBase != null && hRowBase && Number(hRowBase.played || 0) <= hBase) ||
        (aBase != null && aRowBase && Number(aRowBase.played || 0) <= aBase);
      if (notCountedYet) pendingGames.push(g);
    }
  }

  if (!pendingGames.length) {
    return { ...base, live: false, rows: base.rows.map((r) => ({ ...r, delta: 0, live: false, live_result: "" })) };
  }

  const zoneByRank = new Map();
  const cloned = base.rows.map((r, i) => {
    const rk = Number(r.rank) || (i + 1);
    zoneByRank.set(rk, { zone: r.zone || "", zone_label: r.zone_label || "", zone_color: r.zone_color || "" });
    return { ...r, base_rank: rk, delta: 0, live: false, live_result: "" };
  });

  const norm = (s) => String(s || "").normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase().trim();
  const findRow = (teamId, teamName) => {
    if (teamId) {
      const byId = cloned.find((r) => String(r.team_id) === String(teamId));
      if (byId) return byId;
    }
    const q = norm(teamName);
    if (!q) return null;
    return cloned.find((r) => {
      const t = norm(r.team);
      return t === q || (q.length >= 4 && t.includes(q)) || (t.length >= 4 && q.includes(t));
    }) || null;
  };

  let applied = 0;
  for (const g of pendingGames) {
    const hRow = findRow(g.home_id, g.home);
    const aRow = findRow(g.away_id, g.away);
    if (!hRow && !aRow) continue;
    const hs = Number.parseInt(g.home_score, 10) || 0;
    const as = Number.parseInt(g.away_score, 10) || 0;
    if (hRow) {
      hRow.played += 1;
      hRow.goals_for = (Number(hRow.goals_for) || 0) + hs;
      hRow.goals_against = (Number(hRow.goals_against) || 0) + as;
      hRow.gd = (Number(hRow.gd) || 0) + (hs - as);
      if (hs > as) { hRow.points += 3; hRow.wins += 1; hRow.live_result = "W"; }
      else if (hs === as) { hRow.points += 1; hRow.draws += 1; hRow.live_result = "D"; }
      else { hRow.losses += 1; hRow.live_result = "L"; }
      hRow.live = true;
      applied++;
    }
    if (aRow) {
      aRow.played += 1;
      aRow.goals_for = (Number(aRow.goals_for) || 0) + as;
      aRow.goals_against = (Number(aRow.goals_against) || 0) + hs;
      aRow.gd = (Number(aRow.gd) || 0) + (as - hs);
      if (as > hs) { aRow.points += 3; aRow.wins += 1; aRow.live_result = "W"; }
      else if (as === hs) { aRow.points += 1; aRow.draws += 1; aRow.live_result = "D"; }
      else { aRow.losses += 1; aRow.live_result = "L"; }
      aRow.live = true;
      applied++;
    }
  }

  if (!applied) return { ...base, live: false, rows: cloned };

  const winsFirst = slug === "bra.1" || slug === "bra.2";
  cloned.sort((a, b) => {
    if (b.points !== a.points) return b.points - a.points;
    if (winsFirst && b.wins !== a.wins) return b.wins - a.wins;
    if (b.gd !== a.gd) return b.gd - a.gd;
    if (b.goals_for !== a.goals_for) return b.goals_for - a.goals_for;
    if (!winsFirst && b.wins !== a.wins) return b.wins - a.wins;
    return a.base_rank - b.base_rank;
  });

  const rows = cloned.map((r, i) => {
    const newRank = i + 1;
    const z = zoneByRank.get(newRank) || { zone: "", zone_label: "", zone_color: "" };
    return {
      ...r,
      rank: newRank,
      delta: r.base_rank - newRank,
      zone: z.zone,
      zone_label: z.zone_label,
      zone_color: z.zone_color,
    };
  });
  return { ...base, live: liveGames.length > 0, rows, updated_at: now() };
}

function standingsCatalogPublic() {
  return STANDINGS_CATALOG.map((c) => ({ country: c.country, flag: c.flag, leagues: c.leagues.map((l) => ({ slug: l.slug, label: l.label })) }));
}

// ---------------------------------------------------------------- Placar ao vivo turbo (v0.12)
// Cada campeonato tem o próprio cache do scoreboard do ESPN. Quando há jogo rolando
// (ou prestes a começar) o cache dura só LIVE_TTL_MS; sem jogo, IDLE_TTL_MS.
const LIVE_TTL_MS = 3e3;
const IDLE_TTL_MS = 3 * 60e3;
// Se o ESPN deixar um jogo "travado" como ao vivo, depois desse tempo do início tratamos como encerrado.
const STALE_LIVE_MS = 4 * 3600e3;

function brtDayLabel(iso) {
  const dt = new Date(iso);
  const brt = new Date(dt.getTime() - 3 * 3600e3);
  const nowBrt = new Date(Date.now() - 3 * 3600e3);
  const dm = (d) => `${String(d.getUTCDate()).padStart(2, "0")}/${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
  const hh = String(brt.getUTCHours()).padStart(2, "0");
  const mm = String(brt.getUTCMinutes()).padStart(2, "0");
  const dStr = dm(brt);
  const dayLabel = dStr === dm(nowBrt) ? "Hoje" : dStr === dm(new Date(nowBrt.getTime() + 86400e3)) ? "Amanhã" : dStr;
  return `${dayLabel} · ${hh}:${mm}`;
}

// Converte o status do ESPN em { state, status_text, clock }.
function matchStatus(statusObj, dateIso) {
  const st = statusObj?.type || {};
  const name = String(st.name || "").toUpperCase();
  let state = st.state || "pre";
  const clock = String(statusObj?.displayClock || "");
  const kickoff = Date.parse(dateIso || "");

  if (state === "in" && !Number.isNaN(kickoff) && Date.now() - kickoff > STALE_LIVE_MS) state = "post";
  if (st.completed === true && state !== "post") state = "post";

  let text = st.shortDetail || st.detail || "";
  if (state === "pre") {
    if (name.includes("POSTPONED")) text = "Adiado";
    else if (name.includes("CANCEL")) text = "Cancelado";
    else if (dateIso) { try { text = brtDayLabel(dateIso); } catch (_) {} }
  } else if (state === "post") {
    if (name.includes("POSTPONED")) text = "Adiado";
    else if (name.includes("CANCEL")) text = "Cancelado";
    else if (name.includes("ABANDON")) text = "Interrompido";
    else if (name.includes("PEN") || name.includes("SHOOTOUT")) text = "Encerrado (pênaltis)";
    else if (name.includes("AET") || name.includes("EXTRA")) text = "Encerrado (prorrogação)";
    else text = "Encerrado";
  } else {
    if (name.includes("HALFTIME")) text = "Intervalo";
    else if (name.includes("END_OF_REGULATION") || name.includes("END_REGULATION")) text = "Fim do tempo normal";
    else if (name.includes("SHOOTOUT")) text = "Pênaltis";
    else if (clock) text = clock;
  }
  return { state, status_text: text, clock: state === "in" ? clock : "" };
}

// Lances (gols e cartões) a partir de competitions[0].details — é o que o ESPN atualiza primeiro.
function parseScoreboardDetails(comp, homeId) {
  const out = [];
  for (const d of comp?.details || []) {
    const t = String(d?.type?.text || "").toLowerCase();
    const isGoal = d?.scoringPlay === true || t.includes("goal") || t.includes("gol");
    const isRed = d?.redCard === true || t.includes("red") || t.includes("vermelho");
    const isYellow = !isRed && (d?.yellowCard === true || t.includes("yellow") || t.includes("amarelo"));
    if (!isGoal && !isYellow && !isRed) continue;
    const teamId = String(d?.team?.id || "");
    let player = d?.athletesInvolved?.[0]?.displayName || d?.athletesInvolved?.[0]?.shortName || "";
    if (isGoal && d?.ownGoal) player = player ? `${player} (contra)` : "Gol contra";
    else if (isGoal && d?.penaltyKick) player = player ? `${player} (pên.)` : "Pênalti";
    out.push({
      clock: String(d?.clock?.displayValue || ""),
      kind: isGoal ? "goal" : isRed ? "red" : "yellow",
      side: teamId && teamId === homeId ? "home" : "away",
      player: String(player).slice(0, 60),
    });
  }
  return out;
}

function brtDateKey(ms = Date.now()) {
  const d = new Date(ms - 3 * 3600e3);
  return `${d.getUTCFullYear()}${String(d.getUTCMonth() + 1).padStart(2, "0")}${String(d.getUTCDate()).padStart(2, "0")}`;
}

async function getLeagueScoreboard(env, lg, opts = {}) {
  const date = /^\d{8}$/.test(String(opts.date || "")) ? String(opts.date) : "";
  const key = `sports:sb:${lg.slug}${date ? ":" + date : ""}:v1`;
  const cached = await kvGet(env, key);
  if (cached) {
    const age = now() - cached.updated_at;
    const hot = !!cached.value?.hot;
    const past = date && date < brtDateKey();
    // "force" (puxar para atualizar no app) ainda respeita 5 s para não martelar o ESPN
    const maxAge = opts.force ? 2e3 : hot ? LIVE_TTL_MS : past ? 6 * 3600e3 : IDLE_TTL_MS;
    if (age < maxAge) return cached.value;
  }
  try {
    const data = await getJson(`https://site.api.espn.com/apis/site/v2/sports/soccer/${lg.slug}/scoreboard?lang=pt${date ? "&dates=" + date : ""}`, 8000);
    const events = [];
    let hot = false;
    for (const ev of data?.events || []) {
      const comp = ev.competitions?.[0];
      const comps = comp?.competitors || [];
      const home = comps.find((c) => c.homeAway === "home") || comps[0];
      const away = comps.find((c) => c.homeAway === "away") || comps[1];
      if (!home || !away) continue;
      const date = ev.date || comp?.date || "";
      const stInfo = matchStatus(comp?.status || ev.status, date);
      const kickoff = Date.parse(date);
      // "Quente": jogo rolando ou começando nos próximos 15 min / começou há menos de 3h e ainda não fechou
      if (stInfo.state === "in") hot = true;
      else if (stInfo.state === "pre" && !Number.isNaN(kickoff) && kickoff - now() < 15 * 60e3 && now() - kickoff < 3 * 3600e3) hot = true;
      const bNames = [];
      for (const b of comp?.broadcasts || []) for (const n of b?.names || []) if (n && !bNames.includes(n)) bNames.push(n);
      for (const gb of comp?.geoBroadcasts || []) {
        const n = gb?.media?.shortName || gb?.media?.longName;
        if (n && !bNames.includes(n)) bNames.push(n);
      }
      const homeId = String(home.team?.id || home.id || "");
      events.push({
        id: String(ev.id || ""),
        date,
        home_id: homeId,
        away_id: String(away.team?.id || away.id || ""),
        home: home.team?.shortDisplayName || home.team?.displayName || "",
        home_logo: home.team?.logo || "",
        home_score: String(home.score ?? ""),
        away: away.team?.shortDisplayName || away.team?.displayName || "",
        away_logo: away.team?.logo || "",
        away_score: String(away.score ?? ""),
        raw_stage: comp?.notes?.[0]?.headline || comp?.series?.title || ev?.season?.slug || "",
        broadcasts: bNames,
        ...stInfo,
        events: parseScoreboardDetails(comp, homeId),
      });
    }
    const value = { hot, events };
    await kvSet(env, key, value);
    await recordFinalResults(env, lg.slug, events);
    return value;
  } catch (e) {
    // Sem rede no ESPN: devolve o último cache que tivermos (melhor que nada)
    if (cached) return cached.value;
    throw e;
  }
}

async function getSportsMatches(env, opts = {}) {
  const [res, standingsRes] = await Promise.all([
    Promise.allSettled(SOCCER_LEAGUES.map((lg) => getLeagueScoreboard(env, lg, opts))),
    Promise.allSettled(SOCCER_LEAGUES.map((lg) => getLeagueStandings(env, lg.slug))),
  ]);

  const rankMaps = standingsRes.map((sr) => {
    const byId = new Map();
    const byName = new Map();
    if (sr.status === "fulfilled" && sr.value?.rows) {
      for (const row of sr.value.rows) {
        const info = { rank: row.rank, delta: Number(row.delta || 0) };
        if (row.team_id) byId.set(row.team_id, info);
        if (row.team) byName.set(row.team.toLowerCase(), info);
      }
    }
    return { byId, byName };
  });

  const matches = [];
  res.forEach((r, i) => {
    if (r.status !== "fulfilled") return;
    const lg = SOCCER_LEAGUES[i];
    const rMap = rankMaps[i];
    for (const ev of r.value?.events || []) {
      if (ev.date && !opts.date) {
        const evMs = Date.parse(ev.date);
        const diffH = (evMs - Date.now()) / 3600e3;
        // Ignora jogos antigos (>14h atrás) ou muito distantes (>42h à frente)
        if (!Number.isNaN(evMs) && (diffH < -14 || diffH > 42)) continue;
      }
      const hInfo = lg.knockout ? null : (rMap.byId.get(ev.home_id) || rMap.byName.get(ev.home.toLowerCase()) || null);
      const aInfo = lg.knockout ? null : (rMap.byId.get(ev.away_id) || rMap.byName.get(ev.away.toLowerCase()) || null);
      const homeRank = hInfo?.rank || 0;
      const awayRank = aInfo?.rank || 0;
      const homeDelta = hInfo?.delta || 0;
      const awayDelta = aInfo?.delta || 0;
      matches.push({
        id: ev.id || `${lg.slug}_${matches.length}`,
        league: lg.label,
        league_slug: lg.slug,
        home: ev.home,
        home_logo: ev.home_logo,
        home_score: ev.home_score,
        home_rank: homeRank,
        home_delta: homeDelta,
        away: ev.away,
        away_logo: ev.away_logo,
        away_score: ev.away_score,
        away_rank: awayRank,
        away_delta: awayDelta,
        stage: lg.knockout ? translateStageText(ev.raw_stage) : "",
        state: ev.state,
        status_text: ev.status_text,
        clock: ev.clock || "",
        broadcast: (ev.broadcasts || []).filter((n) => !/peacock|bein|nbc|fanatiz|deportes|fubo|tudn|cbs|paramount\+ us/i.test(String(n))).slice(0, 2).join(", "),
        date_iso: ev.date || "",
      });
    }
  });
  const rank = { in: 0, pre: 1, post: 2 };
  if (opts.date) matches.sort((a, b) => Date.parse(a.date_iso || 0) - Date.parse(b.date_iso || 0) || (rank[a.state] ?? 9) - (rank[b.state] ?? 9));
  else matches.sort((a, b) => (rank[a.state] ?? 9) - (rank[b.state] ?? 9));
  return matches.slice(0, opts.date ? 80 : 40);
}

async function getMatchDetail(env, slug, eventId) {
  const lg = SOCCER_LEAGUES.find((x) => x.slug === slug) || { slug, label: slug };
  // 1) Placar/status/lances pelo scoreboard (atualiza primeiro no ESPN)
  let sb = null;
  try {
    const board = await getLeagueScoreboard(env, lg);
    sb = (board?.events || []).find((e) => e.id === String(eventId)) || null;
  } catch (_) {}

  // 2) Estatísticas/estádio pelo summary — cache curto se ao vivo, longo se encerrado
  const key = `sports:match:${slug}:${eventId}:v5`;
  const cached = await kvGet(env, key);
  // Jogo de outro dia não está no scoreboard de hoje: decide pelo último summary guardado
  const live = sb ? sb.state === "in" : (cached?.value?.state ? cached.value.state === "in" : true);
  const ttl = live ? LIVE_TTL_MS : sb?.state === "post" ? 30 * 60e3 : 5 * 60e3;
  let base = cached && now() - cached.updated_at < ttl ? cached.value : null;

  if (!base) {
    try {
      base = await fetchMatchSummary(slug, eventId);
      await kvSet(env, key, base);
    } catch (e) {
      base = cached?.value || null;
      if (!base && !sb) throw e;
    }
  }
  base = base || { id: String(eventId), league_slug: slug, venue: "", events: [], stats: [] };

  // Junta: lances do scoreboard costumam estar mais completos; se o summary tiver mais, usa o summary.
  const sbEvents = sb?.events || [];
  const events = sbEvents.length >= (base.events?.length || 0) ? sbEvents : base.events;

  const finalState = sb?.state || base.state || "";
  const hs = sb?.home_score ?? base.home_score ?? "";
  const as = sb?.away_score ?? base.away_score ?? "";
  let highlights = null;
  if (finalState === "post" && hs !== "" && as !== "") {
    const dIso = base.date_iso || sb?.date || "";
    const dMs = Date.parse(dIso);
    const ageDays = Number.isNaN(dMs) ? 0 : (now() - dMs) / 86400e3;
    const comp = [standingsLeagueInfo(slug)?.label || lg.label || "", base.stage || ""].filter(Boolean).join(" ");
    highlights = {
      teams_score: `${base.home_full || sb?.home || ""} ${hs} x ${as} ${base.away_full || sb?.away || ""}`.replace(/\s+/g, " ").trim(),
      competition: comp,
      year: Number.isNaN(dMs) ? "" : String(new Date(dMs - 3 * 3600e3).getUTCFullYear()),
      // filtro de data de envio do YouTube: esta semana / este mês / este ano
      sp: ageDays <= 6 ? "EgIIAw%3D%3D" : ageDays <= 30 ? "EgIIBA%3D%3D" : "EgIIBQ%3D%3D",
    };
  }
  return {
    ...base,
    id: String(eventId),
    league_slug: slug,
    highlights,
    state: sb?.state || base.state || "",
    status_text: sb?.status_text || base.status_text || "",
    clock: sb?.clock || base.clock || "",
    home_score: sb?.home_score ?? base.home_score ?? "",
    away_score: sb?.away_score ?? base.away_score ?? "",
    events: (events || []).slice(0, 30),
    refresh_s: (sb?.state || base.state) === "in" ? 5 : 0,
    updated_at: now(),
  };
}

function searchName(team) {
  const full = String(team?.displayName || "").trim();
  const short = String(team?.shortDisplayName || "").trim();
  if (short && full.toLowerCase().startsWith(short.toLowerCase())) return short;
  return full || short;
}

async function fetchMatchSummary(slug, eventId) {
  const data = await getJson(`https://site.api.espn.com/apis/site/v2/sports/soccer/${encodeURIComponent(slug)}/summary?event=${encodeURIComponent(eventId)}&lang=pt`, 9000);
  const comp = data?.header?.competitions?.[0] || {};
  const comps = comp?.competitors || [];
  const home = comps.find((c) => c.homeAway === "home") || comps[0] || {};
  const away = comps.find((c) => c.homeAway === "away") || comps[1] || {};
  const homeId = String(home?.id || home?.team?.id || "");
  const venue = data?.gameInfo?.venue?.fullName || "";
  const city = data?.gameInfo?.venue?.address?.city || "";
  const stInfo = matchStatus(comp?.status, comp?.date || "");

  const isRealGoalPlay = (playType, playText, scoringPlay) => {
    const pt = String(playType || "").trim().toLowerCase();
    const tx = String(playText || "").trim().toLowerCase();
    const both = pt + " " + tx;
    if (/anulado|disallowed|overturned|no goal|não valeu|sem gol/.test(both)) return false;
    if (scoringPlay === true) return true;
    if (/shot|chute|finaliza|save|defend|kick|tiro de meta|miss|fora|post|trave|block|bloque|attempt|chance|offside|impedimento/.test(pt)) return false;
    if (/finalização defendida|chute defendido|defesa|para fora|na trave|tiro de meta|bloquead/.test(tx)) return false;
    return /^(goal|gol|own goal|gol contra|penalty\s*[-–]\s*scored|pênalti convertido)\b/.test(pt)
      || /^(gol!|gool|goool|goal!)/.test(tx);
  };

  // v0.17 — lance a lance (vem no idioma que o ESPN mandar; com lang=pt costuma ser português)
  const commentary = [];
  for (const c of data?.commentary || []) {
    const text = String(c?.text || "").trim();
    if (!text) continue;
    commentary.push({
      seq: Number(c?.sequence ?? commentary.length),
      clock: String(c?.time?.displayValue || ""),
      text: text.slice(0, 280),
      type: String(c?.play?.type?.text || ""),
      goal: isRealGoalPlay(c?.play?.type?.text, text, c?.play?.scoringPlay),
    });
  }
  commentary.sort((a, b) => b.seq - a.seq);

  const events = [];
  for (const ev of data?.keyEvents || []) {
    const t = String(ev?.type?.text || "").toLowerCase();
    const isGoal = isRealGoalPlay(ev?.type?.text, ev?.shortText || ev?.text, ev?.scoringPlay);
    const isYellow = t.includes("yellow") || t.includes("amarelo");
    const isRed = t.includes("red") || t.includes("vermelho");
    if (!isGoal && !isYellow && !isRed) continue;
    const kind = isGoal ? "goal" : isRed ? "red" : "yellow";
    const teamId = String(ev?.team?.id || "");
    const side = teamId && teamId === homeId ? "home" : "away";
    const player = ev?.participants?.[0]?.athlete?.displayName || ev?.shortText || ev?.text || "";
    events.push({ clock: ev?.clock?.displayValue || "", kind, side, player: String(player).slice(0, 60) });
  }

  const bsTeams = data?.boxscore?.teams || [];
  const hBs = bsTeams.find((t) => String(t?.team?.id) === homeId) || bsTeams[0];
  const aBs = bsTeams.find((t) => String(t?.team?.id) !== homeId) || bsTeams[1];
  const findStat = (teamObj, names) => {
    for (const n of names) {
      const s = (teamObj?.statistics || []).find((x) => x.name === n || x.label === n);
      if (s?.displayValue != null) return String(s.displayValue);
    }
    return "0";
  };
  const pct = (v) => v + (v.includes("%") ? "" : "%");
  const stats = [
    { label: "Posse de bola", home: pct(findStat(hBs, ["possessionPct"])), away: pct(findStat(aBs, ["possessionPct"])) },
    { label: "Finalizações", home: findStat(hBs, ["totalShots"]), away: findStat(aBs, ["totalShots"]) },
    { label: "No gol", home: findStat(hBs, ["shotsOnTarget"]), away: findStat(aBs, ["shotsOnTarget"]) },
    { label: "Escanteios", home: findStat(hBs, ["wonCorners"]), away: findStat(aBs, ["wonCorners"]) },
    { label: "Faltas", home: findStat(hBs, ["foulsCommitted"]), away: findStat(aBs, ["foulsCommitted"]) },
  ];

  // v0.19 — Escalações (rosters do ESPN, geralmente disponíveis ~45 min antes do jogo)
  const parseRoster = (rObj) => {
    if (!rObj || !Array.isArray(rObj.roster)) return { formation: "", starters: [], bench: [] };
    const starters = [];
    const bench = [];
    for (const p of rObj.roster) {
      const ath = p?.athlete || {};
      const item = {
        name: String(ath.displayName || ath.shortName || "").trim(),
        jersey: String(p?.jersey || ath.jersey || "").trim(),
        position: String(p?.position?.abbreviation || ath.position?.abbreviation || p?.position?.displayName || "").trim(),
        starter: !!p?.starter,
      };
      if (!item.name) continue;
      if (item.starter) starters.push(item);
      else bench.push(item);
    }
    return {
      formation: String(rObj.formation || "").trim(),
      starters: starters.slice(0, 15),
      bench: bench.slice(0, 15),
    };
  };
  const rostersArr = Array.isArray(data?.rosters) ? data.rosters : [];
  const homeRosterObj = rostersArr.find((r) => r.homeAway === "home") || rostersArr[0] || null;
  const awayRosterObj = rostersArr.find((r) => r.homeAway === "away") || rostersArr[1] || null;
  const lineups = {
    home: parseRoster(homeRosterObj),
    away: parseRoster(awayRosterObj),
  };

  return {
    id: String(eventId),
    league_slug: slug,
    venue: [venue, city].filter(Boolean).join(" · "),
    state: stInfo.state,
    status_text: stInfo.status_text,
    clock: stInfo.clock,
    home_score: String(home?.score ?? ""),
    away_score: String(away?.score ?? ""),
    events: events.slice(0, 30),
    stats,
    commentary: commentary.slice(0, 120),
    lineups,
    // Nome para a busca: o curto quando ele é o começo do completo ("Vasco" de "Vasco da Gama"), senão o completo ("Atlético de Madrid")
    home_full: searchName(home?.team),
    away_full: searchName(away?.team),
    date_iso: comp?.date || "",
    stage: translateStageText(comp?.notes?.[0]?.headline || comp?.series?.title || ""),
  };
}

// ================================================================ v0.15 — Meu time, Histórias, Áudio diário, Bolão

// ---------------------------------------------------------------- Meu time
const TEAM_INDEX_LEAGUES = [
  "bra.1", "bra.2", "eng.1", "esp.1", "ita.1", "ger.1", "fra.1", "por.1", "ned.1", "arg.1", "usa.1", "ksa.1",
  "eng.2", "esp.2", "ita.2", "ger.2", "fra.2",
];

function normTeam(s) {
  return String(s || "")
    .normalize("NFD").replace(/[̀-ͯ]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9 ]+/g, " ")
    .replace(/\b(fc|cf|sc|ec|ac|afc|cd|club|clube|de|da|do|the|futebol|football|calcio|sport|esporte|regatas|ssc|as|us)\b/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

async function getTeamIndex(env) {
  const key = "sports:team_index:v1";
  const cached = await kvGet(env, key);
  if (cached && now() - cached.updated_at < 7 * 86400e3 && (cached.value?.length || 0) > 100) return cached.value;
  const res = await Promise.allSettled(
    TEAM_INDEX_LEAGUES.map((slug) => getJson(`https://site.api.espn.com/apis/site/v2/sports/soccer/${slug}/teams?lang=pt`, 9000))
  );
  const out = [];
  res.forEach((r, i) => {
    if (r.status !== "fulfilled") return;
    const teams = r.value?.sports?.[0]?.leagues?.[0]?.teams || [];
    for (const t of teams) {
      const tm = t.team || t;
      if (!tm?.id) continue;
      out.push({
        id: String(tm.id),
        slug: TEAM_INDEX_LEAGUES[i],
        name: tm.displayName || tm.name || "",
        short: tm.shortDisplayName || tm.displayName || "",
        logo: tm.logos?.[0]?.href || "",
        keys: [...new Set([tm.displayName, tm.shortDisplayName, tm.name, tm.location, tm.nickname].map(normTeam).filter(Boolean))],
      });
    }
  });
  if (out.length) await kvSet(env, key, out);
  return out.length ? out : (cached?.value || []);
}

function findTeam(index, query) {
  const q = normTeam(query);
  if (!q) return null;
  let best = null;
  let bestScore = 0;
  for (const t of index) {
    for (const k of t.keys) {
      let sc = 0;
      if (k === q) sc = 100;
      else if (k.startsWith(q + " ") || q.startsWith(k + " ")) sc = 70;
      else if (k.includes(q) || q.includes(k)) sc = Math.min(k.length, q.length) >= 5 ? 50 : 0;
      // ligas principais têm prioridade (ex.: "Barcelona" da Espanha, não o do Equador)
      if (sc > 0) sc -= TEAM_INDEX_LEAGUES.indexOf(t.slug) * 0.1;
      if (sc > bestScore) { bestScore = sc; best = t; }
    }
  }
  return best;
}

function shapeTeamEvent(ev, teamId) {
  const comp = ev?.competitions?.[0] || {};
  const comps = comp.competitors || [];
  const home = comps.find((c) => c.homeAway === "home") || comps[0] || {};
  const away = comps.find((c) => c.homeAway === "away") || comps[1] || {};
  const scoreOf = (c) => {
    const s = c?.score;
    if (s == null) return "";
    if (typeof s === "object") return String(s.displayValue ?? s.value ?? "");
    return String(s);
  };
  const date = ev?.date || comp.date || "";
  const st = matchStatus(comp.status || ev.status, date);
  const bNames = [];
  for (const b of comp.broadcasts || []) {
    const n = b?.media?.shortName || b?.names?.[0];
    if (n && !bNames.includes(n)) bNames.push(n);
  }
  const hs = scoreOf(home);
  const as = scoreOf(away);
  let result = "";
  if (st.state === "post" && hs !== "" && as !== "") {
    const mine = String(home.team?.id || home.id) === teamId ? Number(hs) : Number(as);
    const theirs = String(home.team?.id || home.id) === teamId ? Number(as) : Number(hs);
    result = mine > theirs ? "V" : mine < theirs ? "D" : "E";
  }
  const lg = ev?.league || {};
  return {
    id: String(ev?.id || ""),
    league_slug: lg.slug || "",
    league: standingsLeagueInfo(lg.slug || "")?.label || lg.name || "",
    date_iso: date,
    home: home.team?.shortDisplayName || home.team?.displayName || "",
    home_logo: home.team?.logos?.[0]?.href || home.team?.logo || "",
    away: away.team?.shortDisplayName || away.team?.displayName || "",
    away_logo: away.team?.logos?.[0]?.href || away.team?.logo || "",
    home_score: hs,
    away_score: as,
    state: st.state,
    status_text: st.status_text,
    broadcast: bNames.slice(0, 2).join(", "),
    result,
  };
}

async function getTeamOverview(env, query) {
  const index = await getTeamIndex(env);
  const t = findTeam(index, query);
  if (!t) return { found: false, query };
  const key = `sports:team:${t.slug}:${t.id}:v2`;
  const cached = await kvGet(env, key);
  if (cached) {
    const hot = cached.value?.live || (cached.value?.next?.[0] && Date.parse(cached.value.next[0].date_iso) - now() < 15 * 60e3);
    if (now() - cached.updated_at < (hot ? LIVE_TTL_MS : 10 * 60e3)) return cached.value;
  }
  const base = `https://site.api.espn.com/apis/site/v2/sports/soccer/${t.slug}/teams/${t.id}/schedule`;
  const [fx, past, table, sbRes] = await Promise.allSettled([
    getJson(`${base}?fixture=true&lang=pt`, 9000),
    getJson(`${base}?lang=pt`, 9000),
    getLeagueStandings(env, t.slug),
    getLeagueScoreboard(env, { slug: t.slug, label: standingsLeagueInfo(t.slug)?.label || t.slug }),
  ]);
  const fixtures = fx.status === "fulfilled" ? (fx.value?.events || []).map((e) => shapeTeamEvent(e, t.id)) : [];
  const played = past.status === "fulfilled" ? (past.value?.events || []).map((e) => shapeTeamEvent(e, t.id)) : [];
  let live = fixtures.find((m) => m.state === "in") || null;
  // O endpoint /teams/{id}/schedule da ESPN congela placar/relógio durante o jogo; sobrepõe com o scoreboard ao vivo (5s)
  const sbEvents = sbRes.status === "fulfilled" ? (sbRes.value?.events || []) : [];
  let sbLive = sbEvents.find((e) => e.state === "in" && (String(e.home_id) === String(t.id) || String(e.away_id) === String(t.id))) || null;
  if (!sbLive && live && live.league_slug && live.league_slug !== t.slug) {
    try {
      const extraSb = await getLeagueScoreboard(env, { slug: live.league_slug, label: live.league || live.league_slug });
      sbLive = (extraSb?.events || []).find((e) => String(e.id) === String(live.id)) || null;
    } catch (_) {}
  }
  if (sbLive) {
    live = {
      ...(live || {
        id: sbLive.id,
        league_slug: t.slug,
        league: standingsLeagueInfo(t.slug)?.label || t.slug,
        date_iso: sbLive.date || "",
        home: sbLive.home,
        home_logo: sbLive.home_logo,
        away: sbLive.away,
        away_logo: sbLive.away_logo,
        broadcast: "",
        result: "",
      }),
      state: sbLive.state,
      status_text: sbLive.status_text || sbLive.clock || live?.status_text || "",
      home_score: String(sbLive.home_score ?? live?.home_score ?? "0"),
      away_score: String(sbLive.away_score ?? live?.away_score ?? "0"),
    };
  }
  const next = fixtures
    .filter((m) => m.state === "pre" && Date.parse(m.date_iso) > now() - 3 * 3600e3)
    .sort((a, b) => Date.parse(a.date_iso) - Date.parse(b.date_iso))
    .slice(0, 6);
  const last = played
    .filter((m) => m.state === "post")
    .sort((a, b) => Date.parse(b.date_iso) - Date.parse(a.date_iso))
    .slice(0, 6);

  let standing = null;
  if (table.status === "fulfilled" && table.value?.rows?.length) {
    const rows = table.value.rows;
    const idx = rows.findIndex((r) => r.team_id === t.id);
    if (idx >= 0) {
      const from = Math.max(0, Math.min(idx - 2, rows.length - 5));
      standing = {
        league_slug: t.slug,
        league: table.value.label,
        rank: rows[idx].rank,
        points: rows[idx].points,
        played: rows[idx].played,
        zone_label: rows[idx].zone_label || "",
        zone_color: rows[idx].zone_color || "",
        around: rows.slice(from, from + 5),
      };
    }
  }
  const out = {
    found: true,
    team: { id: t.id, name: t.short || t.name, full_name: t.name, logo: t.logo, league_slug: t.slug, league: standingsLeagueInfo(t.slug)?.label || t.slug },
    live,
    next,
    last,
    standing,
    updated_at: now(),
  };
  await kvSet(env, key, out);
  return out;
}

// ---------------------------------------------------------------- Histórias (mesma notícia em várias fontes)
const STORY_STOP = new Set((
  "para pela pelo pelos pelas como mais menos sobre entre apos após antes depois desde ainda onde quando quem qual quais " +
  "este esta isso esse essa aquele aquela seus suas meus minhas nossa nosso eles elas voce você todos todas muito muita " +
  "diz dizem afirma veja video vídeo fotos foto hoje ontem amanha amanhã agora novo nova novos novas pode podem deve devem " +
  "será sera foram fazer feito tem têm terá contra durante após sendo está estão estava brasil brasileiro brasileira " +
  "with from that this have will what when where which their about after before more than over says said into your"
).split(/\s+/));

function storyTokens(title) {
  return [...new Set(
    String(title || "")
      .normalize("NFD").replace(/[̀-ͯ]/g, "")
      .toLowerCase()
      .replace(/[^a-z0-9 ]+/g, " ")
      .split(/\s+/)
      .filter((w) => (w.length >= 4 || /^\d{2,}$/.test(w)) && !STORY_STOP.has(w))
  )];
}

function stripHtml(s) {
  return decodeEntities(String(s || "").replace(/<[^>]+>/g, " ")).replace(/\s+/g, " ").trim();
}

function cleanSpokenText(s) {
  return stripHtml(s)
    .replace(/[\u{1F000}-\u{1FAFF}\u{2600}-\u{27BF}\u{2300}-\u{23FF}\u{2B00}-\u{2BFF}\u{FE0E}\u{FE0F}\u{200D}]+/gu, " ")
    .replace(/[•▪▸►▶★☆✦✧◆◇○●■□▲△▼▽|¦~^_]+/g, " ")
    // v0.44 — Remove legendas/créditos de foto e agência sem apagar texto real da matéria
    .replace(/^[^.!?]{0,120}\b(?:REUTERS|AFP|AP Photo|Getty Images|EFE)\/[^.!?]{0,100}?\/(?:Ilustra[çc][ãa]o|Arquivo|File Photo)\b/g, "")
    .replace(/\b(?:REUTERS|AFP|AP Photo|Getty Images|EFE)\/[A-ZÀ-ÿ][a-zà-ÿ]+(?:\s+[A-ZÀ-ÿ][a-zà-ÿ]+){0,2}(?:\/(?:Ilustra[çc][ãa]o|Arquivo|File Photo))?(?:\s+e\s+(?:REUTERS|AFP)\/[A-ZÀ-ÿ][a-zà-ÿ]+(?:\s+[A-ZÀ-ÿ][a-zà-ÿ]+){0,2}(?:\/(?:Ilustra[çc][ãa]o|Arquivo|File Photo))?)?/g, "")
    .replace(/\b(?:Foto|Cr[ée]dito|Imagem|Reprodu[çc][ãa]o|Divulga[çc][ãa]o)\s*:\s*(?:[A-ZÀ-ÿ][^\s.,;!?\n]*(?:\s+(?:da|de|do|dos|das|e|[A-ZÀ-ÿ][^\s.,;!?\n]*)){0,5})\.?/g, "")
    .replace(/\b(?:NOT[ÍI]CIA|V[ÍI]DEO|FOTO|V[ÍI]DEOS)\s*:\s*/gi, "")
    .replace(/(?<!\d)\s*[—–]\s*(?!\d)/g, ", ")
    .replace(/^[.,;:\s\/]+/, "")
    .replace(/\s+([.,!?;:])/g, "$1")
    .replace(/\.{4,}/g, "...")
    .replace(/([,!?;:])\1+/g, "$1")
    .replace(/\s+/g, " ")
    .trim();
}

const DANGLING_END_WORDS = /\s+(?:apenas|somente|para|com|sem|de|do|da|dos|das|em|no|na|nos|nas|que|e|ou|por|pelo|pela|pelos|pelas|mas|entre|sobre|como|um|uma|uns|umas|ao|aos|[àa]|[àa]s|se|tamb[ée]m|ainda|j[áa]|mais|menos|muito|onde|quando|quem|cujo|cuja)$/i;

function smartTruncate(text, max = 320) {
  const t = String(text || "").trim();
  if (t.length <= max) {
    if (/[.!?]$/.test(t) && !t.endsWith("...")) return t;
    let base = t.replace(/\.{3,}$/, "").replace(/[,;:\-—–\s]+$/, "").trim();
    for (let k = 0; k < 3 && DANGLING_END_WORDS.test(base); k++) base = base.replace(DANGLING_END_WORDS, "").trim();
    return base ? (/[.!?]$/.test(base) ? base : `${base}.`) : t;
  }
  const probe = t.slice(0, max + 1);
  const sentEnd = Math.max(probe.lastIndexOf(". "), probe.lastIndexOf("! "), probe.lastIndexOf("? "));
  if (sentEnd >= Math.floor(max * 0.35) && sentEnd + 1 <= max) {
    return probe.slice(0, sentEnd + 1).trim();
  }
  const sp = probe.lastIndexOf(" ");
  let cut = (sp > 0 ? probe.slice(0, sp) : t.slice(0, max)).replace(/[,;:\-—–\s]+$/, "").trim();
  for (let k = 0; k < 3 && DANGLING_END_WORDS.test(cut); k++) cut = cut.replace(DANGLING_END_WORDS, "").trim();
  return /[.!?]$/.test(cut) ? cut : `${cut}.`;
}

function firstSentences(text, n = 2, max = 320) {
  const t = cleanSpokenText(text);
  if (!t) return "";
  const parts = (t.match(/[^.!?]+(?:[.!?]+(?:\s|$)|$)/g) || [t]).map((x) => x.trim()).filter(Boolean);
  let out = "";
  for (let i = 0; i < Math.min(n, parts.length); i++) {
    const candidate = out ? `${out} ${parts[i]}` : parts[i];
    if (candidate.length <= max) {
      out = candidate;
    } else if (!out) {
      out = smartTruncate(parts[i], max);
      break;
    } else {
      break;
    }
  }
  return smartTruncate(out || t, max);
}

async function aiSummarize(env, story) {
  if (!env.AI) return null;
  const material = story.items.slice(0, 5).map((a, i) => `Fonte ${i + 1} (${a.brand}): ${a.title}. ${stripHtml(a.summary).slice(0, 400)}`).join("\n");
  const prompt = [
    { role: "system", content: "Você é editor de um app de notícias brasileiro. Responda SOMENTE com JSON válido, em português do Brasil, sem inventar fatos que não estejam nas fontes." },
    { role: "user", content: `Resuma o fato abaixo, que aparece em várias fontes.\n${material}\n\nResponda neste formato JSON: {"titulo": "manchete curta e neutra (até 90 caracteres)", "resumo": "2 ou 3 frases com o essencial", "por_que_importa": "1 frase explicando o impacto para o leitor"}` },
  ];
  try {
    const run = env.AI.run("@cf/meta/llama-3.1-8b-instruct", { messages: prompt, max_tokens: 320, temperature: 0.2 });
    const r = await Promise.race([run, new Promise((_, rej) => setTimeout(() => rej(new Error("timeout")), 15000))]);
    const txt = String(r?.response || "");
    const m = txt.match(/\{[\s\S]*\}/);
    if (!m) return null;
    const j = JSON.parse(m[0]);
    if (!j.resumo) return null;
    return {
      title: String(j.titulo || "").slice(0, 120),
      summary: String(j.resumo).slice(0, 600),
      why: String(j.por_que_importa || "").slice(0, 240),
    };
  } catch (_) {
    return null;
  }
}

async function buildStories(env, { useAi = true, aiBudget = 6 } = {}) {
  const since = now() - 36 * 3600e3;
  const { results } = await env.DB.prepare(
    `SELECT ${ARTICLE_COLS} FROM articles a LEFT JOIN sources s ON s.id=a.source_id
     WHERE a.hidden=0 AND a.published > ? AND COALESCE(a.lang,'pt')='pt' ORDER BY a.published DESC LIMIT 300`
  ).bind(since).all();
  const arts = (results || []).map(shapeArticle).map((a) => ({ ...a, tk: storyTokens(a.title) })).filter((a) => a.tk.length >= 2);

  const clusters = [];
  for (const a of arts) {
    let target = null;
    let bestSim = 0;
    for (const c of clusters) {
      for (const b of c.items) {
        const shared = a.tk.filter((w) => b.tk.includes(w)).length;
        const jac = shared / (a.tk.length + b.tk.length - shared);
        const sim = shared >= 3 ? Math.max(jac, 0.4) : jac;
        if (sim > bestSim) { bestSim = sim; target = c; }
      }
    }
    if (target && bestSim >= 0.34) target.items.push(a);
    else clusters.push({ items: [a] });
  }

  const stories = [];
  for (const c of clusters) {
    const brands = [...new Set(c.items.map((x) => x.brand))];
    if (brands.length < 2) continue;
    // um item por fonte, mais recente primeiro
    const seen = new Set();
    const items = c.items.filter((x) => (seen.has(x.brand) ? false : (seen.add(x.brand), true)));
    const lead = items.find((x) => x.image) || items[0];
    const longest = items.reduce((p, x) => (stripHtml(x.summary).length > stripHtml(p.summary).length ? x : p), items[0]);
    const key = items.map((x) => x.id).sort((x, y) => x - y).slice(0, 4).join("-");
    stories.push({
      key,
      title: lead.title,
      summary: firstSentences(longest.summary || lead.summary, 2),
      why: "",
      image: lead.image || "",
      category: lead.category,
      published: Math.max(...items.map((x) => x.published)),
      source_count: brands.length,
      items: items.slice(0, 6).map(({ tk, ...rest }) => rest),
      ai: false,
    });
  }
  stories.sort((x, y) => y.source_count * 3 + y.published / 3600e3 - (x.source_count * 3 + x.published / 3600e3));
  const top = stories.slice(0, 12);

  let budget = useAi ? aiBudget : 0;
  for (const s of top) {
    const cacheKey = `story_sum:${s.key}`;
    const c = await kvGet(env, cacheKey);
    if (c?.value) {
      Object.assign(s, { ...c.value, title: c.value.title || s.title, ai: true });
      continue;
    }
    if (budget <= 0) continue;
    budget--;
    const ai = await aiSummarize(env, s);
    if (ai) {
      await kvSet(env, cacheKey, ai);
      Object.assign(s, { ...ai, title: ai.title || s.title, ai: true });
    }
  }
  await kvSet(env, "stories:v1", top);
  return top;
}

async function getStories(env) {
  const cached = await kvGet(env, "stories:v1");
  if (cached && now() - cached.updated_at < 15 * 60e3) return cached.value;
  // Rápido (sem IA) na hora; a IA completa os resumos no cron
  try {
    return await buildStories(env, { useAi: true, aiBudget: 0 });
  } catch (_) {
    return cached?.value || [];
  }
}

// ---------------------------------------------------------------- Harpia em 5 minutos
function brtNowParts() {
  const d = new Date(Date.now() - 3 * 3600e3);
  const dias = ["domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado"];
  const meses = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];
  const h = d.getUTCHours();
  return {
    greeting: h < 12 ? "Bom dia" : h < 18 ? "Boa tarde" : "Boa noite",
    dateText: `${dias[d.getUTCDay()]}, ${d.getUTCDate()} de ${meses[d.getUTCMonth()]}`,
  };
}

function spokenPct(v) {
  const n = Number(v || 0);
  const abs = Math.abs(n).toFixed(1).replace(".", ",");
  return n >= 0 ? `sobe ${abs}%` : `cai ${abs}%`;
}

async function buildDailyAudio(env, url) {
  const teams = (url.searchParams.get("teams") || "").split("|").map((s) => s.trim()).filter(Boolean).slice(0, 3);
  const { greeting, dateText } = brtNowParts();
  const uname = (url.searchParams.get("name") || "").replace(/[^\p{L}\p{N} '-]/gu, "").trim().slice(0, 20);
  const picked = topicsFromUrl(url);
  const personalized = picked.length > 0;
  const [weather, stories, fin, topNews] = await Promise.all([
    weatherFor(env, url).catch(() => null),
    getStories(env).catch(() => []),
    financeData(env).catch(() => ({ quotes: [] })),
    personalized ? Promise.resolve([]) : queryArticles(env, { limit: 8, lang: "pt" }).catch(() => []),
  ]);
  const paragraphs = [];
  paragraphs.push({ kind: "intro", title: "Abertura", text: `${greeting}${uname ? ", " + uname : ""}! Este é o Harpia em 5 minutos de ${dateText}. Vamos ao que importa.` });

  if (weather) {
    paragraphs.push({
      kind: "weather",
      title: "Clima",
      text: `No clima: agora faz ${weather.temp} graus, ${String(weather.description || "").toLowerCase()}. A máxima prevista é de ${weather.max} e a mínima de ${weather.min} graus.${weather.alert?.message ? " Atenção: " + weather.alert.message : ""}`,
    });
  }
  const cats = personalized ? expandTopics(picked) : null;
  let heads;
  if (personalized) {
    const pool = [];
    const seen = new Set();
    const add = (it) => {
      const k = String(it.link || it.items?.[0]?.link || it.title || "").toLowerCase();
      if (!k || seen.has(k)) return;
      seen.add(k);
      pool.push(it);
    };
    stories.filter((st) => cats.includes(st.category)).forEach(add);
    if (pool.length < 8) {
      const more = await queryArticles(env, { categories: cats, limit: 20, lang: "pt" }).catch(() => []);
      more.forEach(add);
    }
    // até 2 por assunto, na ordem escolhida; depois completa com o que sobrar
    const byTopic = picked.map((tp) => pool.filter((it) => expandTopics([tp]).includes(it.category)));
    heads = [];
    for (let round = 0; round < 2 && heads.length < 6; round++) {
      for (const list of byTopic) {
        const it = list.find((x) => !heads.includes(x));
        if (it && heads.length < 6) heads.push(it);
      }
    }
    for (const it of pool) if (heads.length < 6 && !heads.includes(it)) heads.push(it);
    // agrupa por assunto, para falar "Em Tecnologia..." uma vez só
    const rank = (it) => { const i = picked.findIndex((tp) => expandTopics([tp]).includes(it.category)); return i < 0 ? 99 : i; };
    heads = heads.map((it, i) => [it, i]).sort((x, y) => rank(x[0]) - rank(y[0]) || x[1] - y[1]).map((x) => x[0]);
    if (heads.length) {
      paragraphs[0].text += ` Hoje o seu resumo fala de ${humanList(picked.map(topicLabel))}.`;
    }
  } else {
    heads = (stories.length ? stories : topNews).slice(0, 5);
  }
  let lastCat = "";
  heads.forEach((s, i) => {
    const cleanTitle = cleanSpokenText(s.title || "").replace(/[.!?]+$/, "");
    let rawSummary = s.summary ? cleanSpokenText(s.summary) : "";
    // Evita repetir o título literal no início do resumo antes de aplicar o limite de frases
    if (cleanTitle && rawSummary.toLowerCase().startsWith(cleanTitle.toLowerCase())) {
      rawSummary = rawSummary.slice(cleanTitle.length).replace(/^[.:;\-,\s]+/, "").trim();
    }
    const body = rawSummary ? firstSentences(rawSummary, 2, 280) : "";
    const cat = String(s.category || "");
    const lead = personalized
      ? (cat && cat !== lastCat ? `Em ${topicLabel(cat)}. ` : "")
      : (i === 0 ? "Nas manchetes. " : "");
    const fullText = `${lead}${cleanTitle}${cleanTitle ? "." : ""}${body ? " " + body : ""}`.replace(/\s+/g, " ").trim();
    paragraphs.push({
      kind: "news",
      title: personalized ? (cat !== lastCat ? topicLabel(cat) : "") : (i === 0 ? "Manchetes" : ""),
      headline: cleanTitle,
      category: cat,
      text: fullText,
      link: s.link || s.items?.[0]?.link || "",
    });
    lastCat = cat;
  });

  const wantsMarket = !personalized || cats.some((c) => c === "Economia" || c === "Mercados");
  const wantsSports = !personalized || cats.some((c) => c === "Futebol" || c === "Esportes");
  const q = (sym) => (fin.quotes || []).find((x) => x.symbol === sym);
  const mk = [];
  const ibov = q("IBOV"), usd = q("USD"), eur = q("EUR"), btc = q("BTC");
  if (ibov) mk.push(`o Ibovespa ${spokenPct(ibov.change)}, aos ${String(ibov.display || "").replace(/\s*pts$/i, "")} pontos`);
  if (usd) mk.push(`o dólar ${spokenPct(usd.change)}, cotado a ${usd.display}`);
  if (eur) mk.push(`o euro está em ${eur.display}`);
  if (btc) mk.push(`e o bitcoin ${spokenPct(btc.change)}`);
  if (mk.length && wantsMarket) paragraphs.push({ kind: "market", title: "Mercado", text: `No mercado: ${mk.join(", ")}.` });

  for (const name of wantsSports ? teams : []) {
    try {
      const t = await getTeamOverview(env, name);
      if (!t.found) continue;
      const parts = [];
      if (t.live) parts.push(`está jogando agora: ${t.live.home} ${t.live.home_score} a ${t.live.away_score} ${t.live.away}`);
      const l = t.last?.[0];
      if (l && !t.live) parts.push(`no último jogo, ${l.home} ${l.home_score} a ${l.away_score} ${l.away}`);
      const n = t.next?.[0];
      if (n) {
        const lbl = brtDayLabel(n.date_iso);
        const [d, hr] = lbl.split(" · ");
        const when = (/^\d/.test(d) ? `no dia ${d}` : d.toLowerCase()) + (hr ? ` às ${hr}` : "");
        parts.push(`o próximo compromisso é ${n.home} contra ${n.away}, ${when}${n.broadcast ? ", com transmissão de " + n.broadcast : ""}`);
      }
      if (t.standing) parts.push(`na tabela, está em ${t.standing.rank}º lugar com ${t.standing.points} pontos`);
      if (parts.length) paragraphs.push({ kind: "team", title: t.team.name, text: `Sobre o ${t.team.name}: ${parts.join("; ")}.` });
      // v0.53 — Inclui a notícia mais recente do clube no D1 logo após o placar/tabela
      try {
        const kw = String(t.team.name || name || "").trim();
        if (kw.length >= 3) {
          const { results: clubNews } = await env.DB.prepare(
            "SELECT title, summary FROM articles WHERE lower(title) LIKE ? ORDER BY published DESC LIMIT 2"
          ).bind(`%${kw.toLowerCase()}%`).all();
          const latestClub = (clubNews || []).find((a) => a && String(a.title || "").trim().length > 12);
          if (latestClub) {
            const cleanT = cleanSpokenText(latestClub.title || "");
            const cleanS = smartTruncate(cleanSpokenText(latestClub.summary || ""), 210);
            const bodyTxt = cleanS && !cleanS.toLowerCase().startsWith(cleanT.toLowerCase().slice(0, 24))
              ? `${cleanT}. ${cleanS}`
              : cleanT;
            if (cleanT) {
              paragraphs.push({
                kind: "team",
                title: `Última do ${t.team.name}`,
                text: `Última notícia do ${t.team.name}: ${bodyTxt}`,
              });
            }
          }
        }
      } catch (_) {}
    } catch (_) {}
  }

  paragraphs.push({ kind: "outro", title: "", text: "Esse foi o Harpia em 5 minutos. Até a próxima!" });
  return { title: `Harpia em 5 minutos · ${dateText}`, generated_at: now(), topics: picked, paragraphs };
}

// v0.18 — assuntos do resumo diário
const TOPIC_EXPAND = {
  Esportes: ["Esportes", "Futebol", "F1"],
  Economia: ["Economia", "Mercados"],
  Mercados: ["Mercados", "Economia"],
  "Finanças": ["Economia", "Mercados"],
};
function topicsFromUrl(url) {
  const all = [...new Set([...CATEGORIES, "Finanças", "Novelas & TV", "Entretenimento", "Cinema", "Games", "Saúde", "Ciência & Saúde", "Carros", "Música"])];
  const list = (url.searchParams.get("topics") || "").split("|").map((s) => s.trim()).filter((t) => all.includes(t));
  const uniq = [...new Set(list)];
  // todos marcados (ou nenhum) = resumo geral, como antes
  const real = uniq.filter((t) => t !== "Geral");
  const everything = CATEGORIES.filter((c) => c !== "Geral").every((c) => uniq.includes(c));
  return everything || !real.length ? [] : uniq;
}
const EXTRA_EXPAND = {
  "Novelas & TV": ["Novelas & TV"],
  "Cinema": ["Cinema"],
  "Games": ["Games"],
  "Saúde": ["Ciência & Saúde", "Saúde"],
  "Carros": ["Carros"],
  "Música": ["Música"],
  "Brasil": ["Brasil", "Política"],
  "Astronomia": ["Astronomia"],
  "Viagens": ["Viagens"],
  "Gastronomia": ["Gastronomia"],
  "Agro": ["Agro"],
  "Carreira": ["Carreira"],
};
function expandTopics(list) {
  const out = new Set();
  for (const t of list) (EXTRA_EXPAND[t] || TOPIC_EXPAND[t] || [t]).forEach((c) => out.add(c));
  return [...out];
}
function topicLabel(t) {
  return t === "F1" ? "Fórmula 1" : t === "Geral" ? "Geral" : t;
}
function humanList(arr) {
  const a = arr.filter(Boolean);
  if (a.length <= 1) return a.join("");
  return a.slice(0, -1).join(", ") + " e " + a[a.length - 1];
}

// ---------------------------------------------------------------- Bolão entre amigos
let poolSchemaReady = false;
async function ensurePoolSchema(env) {
  if (poolSchemaReady) return;
  await env.DB.batch([
    env.DB.prepare(`CREATE TABLE IF NOT EXISTS pools (
      id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT NOT NULL UNIQUE, name TEXT NOT NULL,
      owner_device TEXT NOT NULL, created_at INTEGER NOT NULL)`),
    env.DB.prepare(`CREATE TABLE IF NOT EXISTS pool_members (
      pool_id INTEGER NOT NULL, device_id TEXT NOT NULL, nickname TEXT NOT NULL, joined_at INTEGER NOT NULL,
      PRIMARY KEY (pool_id, device_id))`),
    env.DB.prepare(`CREATE TABLE IF NOT EXISTS pool_predictions (
      pool_id INTEGER NOT NULL, device_id TEXT NOT NULL, match_id TEXT NOT NULL, league_slug TEXT NOT NULL DEFAULT '',
      home TEXT NOT NULL DEFAULT '', away TEXT NOT NULL DEFAULT '', date_iso TEXT NOT NULL DEFAULT '',
      home_pred INTEGER NOT NULL, away_pred INTEGER NOT NULL, updated_at INTEGER NOT NULL,
      PRIMARY KEY (pool_id, device_id, match_id))`),
    env.DB.prepare(`CREATE TABLE IF NOT EXISTS match_results (
      match_id TEXT PRIMARY KEY, league_slug TEXT NOT NULL DEFAULT '', home TEXT NOT NULL DEFAULT '', away TEXT NOT NULL DEFAULT '',
      home_score INTEGER NOT NULL, away_score INTEGER NOT NULL, date_iso TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL)`),
  ]);
  poolSchemaReady = true;
}

// Chamado quando um scoreboard é baixado do ESPN: guarda placares finais para pontuar o bolão.
async function recordFinalResults(env, slug, events) {
  const finals = (events || []).filter((e) => {
    if (e.state !== "post" || e.home_score === "" || e.away_score === "") return false;
    if (!/^\d+$/.test(e.home_score) || !/^\d+$/.test(e.away_score)) return false;
    return !RECORDED_FINALS.has(`${e.id}:${e.home_score}:${e.away_score}`);
  });
  if (!finals.length) return;
  try {
    await ensurePoolSchema(env);
    await env.DB.batch(finals.slice(0, 20).map((e) =>
      env.DB.prepare(
        `INSERT OR IGNORE INTO match_results (match_id, league_slug, home, away, home_score, away_score, date_iso, updated_at)
         VALUES (?,?,?,?,?,?,?,?)`
      ).bind(e.id, slug, e.home, e.away, Number(e.home_score), Number(e.away_score), e.date || "", now())
    ));
    if (RECORDED_FINALS.size > 500) RECORDED_FINALS.clear();
    finals.slice(0, 20).forEach((e) => RECORDED_FINALS.add(`${e.id}:${e.home_score}:${e.away_score}`));
  } catch (_) {}
}

function poolPoints(hp, ap, hs, as) {
  if (hp === hs && ap === as) return 10;
  const sign = (x) => (x > 0 ? 1 : x < 0 ? -1 : 0);
  if (sign(hp - ap) === sign(hs - as)) return 5;
  return 0;
}

function genPoolCode() {
  const abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let s = "";
  const rnd = crypto.getRandomValues(new Uint8Array(6));
  for (const b of rnd) s += abc[b % abc.length];
  return s;
}

function cleanNick(s) {
  return String(s || "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, 24);
}

async function poolByCode(env, code) {
  return env.DB.prepare("SELECT * FROM pools WHERE code=?").bind(String(code || "").toUpperCase().trim()).first();
}

async function poolDetail(env, pool, deviceId) {
  const [{ results: members }, { results: preds }] = await Promise.all([
    env.DB.prepare("SELECT device_id, nickname, joined_at FROM pool_members WHERE pool_id=? ORDER BY joined_at ASC").bind(pool.id).all(),
    env.DB.prepare(
      `SELECT p.device_id, p.match_id, p.league_slug, p.home, p.away, p.date_iso, p.home_pred, p.away_pred,
              r.home_score AS rh, r.away_score AS ra
       FROM pool_predictions p LEFT JOIN match_results r ON r.match_id = p.match_id
       WHERE p.pool_id=?`
    ).bind(pool.id).all(),
  ]);
  const nick = new Map((members || []).map((m) => [m.device_id, m.nickname]));
  const score = new Map();
  for (const m of members || []) score.set(m.device_id, { points: 0, exact: 0, hits: 0, played: 0 });
  const resultsByMatch = new Map();
  for (const p of preds || []) {
    if (p.rh == null || p.ra == null) continue;
    const pts = poolPoints(p.home_pred, p.away_pred, p.rh, p.ra);
    const sc = score.get(p.device_id);
    if (sc) {
      sc.points += pts;
      sc.played++;
      if (pts === 10) sc.exact++;
      if (pts > 0) sc.hits++;
    }
    if (!resultsByMatch.has(p.match_id)) {
      resultsByMatch.set(p.match_id, { match_id: p.match_id, home: p.home, away: p.away, date_iso: p.date_iso, home_score: p.rh, away_score: p.ra, guesses: [] });
    }
    resultsByMatch.get(p.match_id).guesses.push({ nickname: nick.get(p.device_id) || "?", home_pred: p.home_pred, away_pred: p.away_pred, points: pts, me: p.device_id === deviceId });
  }
  const ranking = [...score.entries()]
    .map(([dev, s]) => ({ nickname: nick.get(dev) || "?", me: dev === deviceId, ...s }))
    .sort((a, b) => b.points - a.points || b.exact - a.exact || a.nickname.localeCompare(b.nickname));
  ranking.forEach((r, i) => (r.position = i + 1));

  // Jogos abertos para palpite: os que ainda não começaram (próximas 48h) da lista de jogos
  const matches = await getSportsMatches(env).catch(() => []);
  const mine = new Map((preds || []).filter((p) => p.device_id === deviceId).map((p) => [p.match_id, p]));
  const open = matches
    .filter((m) => m.state === "pre" && Date.parse(m.date_iso) > now())
    .slice(0, 25)
    .map((m) => ({
      id: m.id, league: m.league, league_slug: m.league_slug, home: m.home, home_logo: m.home_logo,
      away: m.away, away_logo: m.away_logo, date_iso: m.date_iso, status_text: m.status_text,
      my_home: mine.get(m.id)?.home_pred ?? null, my_away: mine.get(m.id)?.away_pred ?? null,
    }));
  const results = [...resultsByMatch.values()].sort((a, b) => Date.parse(b.date_iso || 0) - Date.parse(a.date_iso || 0)).slice(0, 20);
  const pending = (preds || []).filter((p) => p.device_id === deviceId && p.rh == null && !open.some((o) => o.id === p.match_id))
    .map((p) => ({ match_id: p.match_id, home: p.home, away: p.away, date_iso: p.date_iso, home_pred: p.home_pred, away_pred: p.away_pred }));
  return {
    code: pool.code,
    name: pool.name,
    is_owner: pool.owner_device === deviceId,
    is_member: nick.has(deviceId),
    members: (members || []).length,
    ranking,
    open,
    pending,
    results,
    rules: "Placar exato vale 10 pontos. Acertar o vencedor (ou o empate) vale 5. Palpites fecham quando o jogo começa.",
  };
}

async function handlePools(env, request, url, path) {
  await ensurePoolSchema(env);
  const m = request.method;
  if (path === "/api/pools" && m === "GET") {
    const dev = (url.searchParams.get("device_id") || "").trim();
    if (!dev) return err("device_id ausente");
    const { results } = await env.DB.prepare(
      `SELECT p.id, p.code, p.name, p.owner_device, mm.nickname,
              (SELECT COUNT(*) FROM pool_members x WHERE x.pool_id=p.id) AS members
       FROM pool_members mm JOIN pools p ON p.id=mm.pool_id WHERE mm.device_id=? ORDER BY mm.joined_at DESC`
    ).bind(dev).all();
    const pools = [];
    for (const p of results || []) {
      const d = await poolDetail(env, p, dev);
      const meRank = d.ranking.find((r) => r.me);
      pools.push({ code: p.code, name: p.name, members: p.members, is_owner: p.owner_device === dev, nickname: p.nickname, my_points: meRank?.points || 0, my_position: meRank?.position || 0, open_count: d.open.filter((o) => o.my_home == null).length });
    }
    return json({ pools }, 200, { "Cache-Control": "no-store" });
  }
  if (path === "/api/pools" && m === "POST") {
    const b = await readBody(request);
    const dev = String(b.device_id || "").trim();
    const name = cleanNick(b.name) || "Bolão da galera";
    const nickname = cleanNick(b.nickname);
    if (!dev || !nickname) return err("Informe seu apelido.");
    let code = genPoolCode();
    for (let i = 0; i < 4 && (await poolByCode(env, code)); i++) code = genPoolCode();
    const t = now();
    const row = await env.DB.prepare("INSERT INTO pools (code, name, owner_device, created_at) VALUES (?,?,?,?) RETURNING id").bind(code, name, dev, t).first();
    await env.DB.prepare("INSERT OR REPLACE INTO pool_members (pool_id, device_id, nickname, joined_at) VALUES (?,?,?,?)").bind(row.id, dev, nickname, t).run();
    return json({ ok: true, code, name }, 201);
  }
  if (path === "/api/pools/join" && m === "POST") {
    const b = await readBody(request);
    const dev = String(b.device_id || "").trim();
    const nickname = cleanNick(b.nickname);
    const pool = await poolByCode(env, b.code);
    if (!pool) return err("Código de bolão não encontrado.", 404);
    if (!dev || !nickname) return err("Informe seu apelido.");
    const count = await env.DB.prepare("SELECT COUNT(*) AS n FROM pool_members WHERE pool_id=?").bind(pool.id).first();
    if ((count?.n || 0) >= 100) return err("Este bolão já tem 100 participantes.");
    const taken = await env.DB.prepare("SELECT device_id FROM pool_members WHERE pool_id=? AND lower(nickname)=lower(?) AND device_id<>?").bind(pool.id, nickname, dev).first();
    if (taken) return err("Esse apelido já está em uso neste bolão.");
    await env.DB.prepare(
      "INSERT INTO pool_members (pool_id, device_id, nickname, joined_at) VALUES (?,?,?,?) ON CONFLICT(pool_id, device_id) DO UPDATE SET nickname=excluded.nickname"
    ).bind(pool.id, dev, nickname, now()).run();
    return json({ ok: true, code: pool.code, name: pool.name });
  }
  const pm = path.match(/^\/api\/pools\/([A-Za-z0-9]{4,10})(?:\/(predict|leave))?$/);
  if (pm) {
    const pool = await poolByCode(env, pm[1]);
    if (!pool) return err("Bolão não encontrado.", 404);
    if (!pm[2] && m === "GET") {
      const dev = (url.searchParams.get("device_id") || "").trim();
      return json(await poolDetail(env, pool, dev), 200, { "Cache-Control": "no-store" });
    }
    const b = await readBody(request);
    const dev = String(b.device_id || "").trim();
    const member = await env.DB.prepare("SELECT 1 AS ok FROM pool_members WHERE pool_id=? AND device_id=?").bind(pool.id, dev).first();
    if (!member) return err("Você não participa deste bolão.", 403);
    if (pm[2] === "leave" && m === "POST") {
      await env.DB.batch([
        env.DB.prepare("DELETE FROM pool_members WHERE pool_id=? AND device_id=?").bind(pool.id, dev),
        env.DB.prepare("DELETE FROM pool_predictions WHERE pool_id=? AND device_id=?").bind(pool.id, dev),
      ]);
      return json({ ok: true });
    }
    if (pm[2] === "predict" && m === "POST") {
      const hp = Number(b.home_pred), ap = Number(b.away_pred);
      if (!Number.isInteger(hp) || !Number.isInteger(ap) || hp < 0 || ap < 0 || hp > 20 || ap > 20) return err("Placar inválido.");
      const matches = await getSportsMatches(env).catch(() => []);
      const mt = matches.find((x) => x.id === String(b.match_id));
      if (!mt) return err("Jogo não disponível para palpite.", 404);
      if (mt.state !== "pre" || Date.parse(mt.date_iso) <= now()) return err("Palpites encerrados: o jogo já começou.", 409);
      await env.DB.prepare(
        `INSERT INTO pool_predictions (pool_id, device_id, match_id, league_slug, home, away, date_iso, home_pred, away_pred, updated_at)
         VALUES (?,?,?,?,?,?,?,?,?,?)
         ON CONFLICT(pool_id, device_id, match_id) DO UPDATE SET home_pred=excluded.home_pred, away_pred=excluded.away_pred, updated_at=excluded.updated_at`
      ).bind(pool.id, dev, mt.id, mt.league_slug, mt.home, mt.away, mt.date_iso, hp, ap, now()).run();
      return json({ ok: true });
    }
  }
  return null;
}


// ---------------------------------------------------------------- Voz natural (v0.17)
// Provedores, em ordem: Google Cloud TTS (Chirp 3 HD, o mais natural) → Azure Neural → nenhum (o app usa a voz do aparelho).
// Cada trecho gerado fica guardado no D1 por 7 dias: manchetes, mercado e encerramento do "Harpia em 5 minutos"
// são iguais para todo mundo, então só são gerados uma vez por dia. Há um teto mensal de caracteres para nunca estourar a cota grátis.
// Chaves: as do GitHub/wrangler (env) têm prioridade; senão, as coladas no app Admin (guardadas no D1).
async function ttsConfig(env) {
  const saved = (await kvGet(env, "tts:config"))?.value || {};
  const googleKey = env.GOOGLE_TTS_KEY || saved.google_key || "";
  const azureKey = env.AZURE_TTS_KEY || saved.azure_key || "";
  const azureRegion = env.AZURE_TTS_REGION || saved.azure_region || "brazilsouth";
  const provider = googleKey ? "google" : azureKey ? "azure" : "";
  const source = (env.GOOGLE_TTS_KEY || env.AZURE_TTS_KEY) ? "github" : (saved.google_key || saved.azure_key) ? "admin" : "";
  return { provider, googleKey, azureKey, azureRegion, source, saved };
}

function ttsLimit(env, provider) {
  const def = provider === "azure" ? 480000 : 950000;
  const n = Number(env.TTS_MONTHLY_LIMIT || def);
  return Number.isFinite(n) && n > 0 ? n : def;
}

function maskKey(k) {
  return k ? `${k.slice(0, 4)}…${k.slice(-4)}` : "";
}

async function sha1Hex(s) {
  const d = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(s));
  return [...new Uint8Array(d)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

function b64ToBytes(b64) {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function bytesToB64(bytes) {
  let bin = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) bin += String.fromCharCode(...bytes.subarray(i, i + chunk));
  return btoa(bin);
}

let ttsSchemaReady = false;
async function ensureTtsSchema(env) {
  if (ttsSchemaReady) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS tts_cache (k TEXT PRIMARY KEY, b64 TEXT NOT NULL, created_at INTEGER NOT NULL)").run();
  ttsSchemaReady = true;
}

function googleVoice(env, lang, gender) {
  if (lang === "en") return gender === "male" ? "en-US-Chirp3-HD-Charon" : "en-US-Chirp3-HD-Zephyr";
  if (lang === "es") return gender === "male" ? "es-US-Chirp3-HD-Charon" : "es-US-Chirp3-HD-Zephyr";
  return gender === "male" ? (env.GOOGLE_TTS_VOICE_MALE || "pt-BR-Chirp3-HD-Charon") : (env.GOOGLE_TTS_VOICE_FEMALE || "pt-BR-Chirp3-HD-Zephyr");
}

async function googleSynth(env, cfg, text, lang, gender) {
  const languageCode = lang === "en" ? "en-US" : lang === "es" ? "es-US" : "pt-BR";
  const tries = [googleVoice(env, lang, gender)];
  // Reserva caso a voz Chirp 3 HD falhe: Neural2 (também natural, um pouco menos expressiva)
  if (lang === "pt") tries.push(gender === "male" ? "pt-BR-Neural2-B" : "pt-BR-Neural2-A");
  let lastErr = "";
  for (const name of tries) {
    const r = await fetch(`https://texttospeech.googleapis.com/v1/text:synthesize?key=${encodeURIComponent(cfg.googleKey)}`, {
      method: "POST",
      headers: { "Content-Type": "application/json; charset=utf-8" },
      body: JSON.stringify({
        input: { text },
        voice: { languageCode, name },
        audioConfig: { audioEncoding: "MP3" },
      }),
    });
    if (r.ok) {
      const j = await r.json();
      if (j.audioContent) return { ok: true, b64: j.audioContent, voice: name };
      lastErr = "sem áudio";
    } else {
      lastErr = `Google TTS HTTP ${r.status}`;
    }
  }
  return { ok: false, error: lastErr };
}

async function azureSynth(env, cfg, text, lang, gender) {
  const xmlLang = lang === "en" ? "en-US" : lang === "es" ? "es-ES" : "pt-BR";
  const voice = lang === "en"
    ? (gender === "male" ? "en-US-GuyNeural" : "en-US-JennyNeural")
    : lang === "es"
      ? (gender === "male" ? "es-ES-AlvaroNeural" : "es-ES-ElviraNeural")
      : (gender === "male" ? (env.AZURE_TTS_VOICE_MALE || "pt-BR-AntonioNeural") : (env.AZURE_TTS_VOICE_FEMALE || "pt-BR-FranciscaNeural"));
  const region = cfg.azureRegion || "brazilsouth";
  const esc = text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
  const ssml = `<speak version='1.0' xml:lang='${xmlLang}'><voice name='${voice}'>${esc}</voice></speak>`;
  const r = await fetch(`https://${region}.tts.speech.microsoft.com/cognitiveservices/v1`, {
    method: "POST",
    headers: {
      "Ocp-Apim-Subscription-Key": cfg.azureKey,
      "Content-Type": "application/ssml+xml",
      "X-Microsoft-OutputFormat": "audio-24khz-48kbitrate-mono-mp3",
      "User-Agent": "HarpiaNoticias-Worker",
    },
    body: ssml,
  });
  if (!r.ok) return { ok: false, error: `Azure TTS HTTP ${r.status}` };
  const bytes = new Uint8Array(await r.arrayBuffer());
  return { ok: true, b64: bytesToB64(bytes), voice };
}

async function synthesizeSpeech(env, b, opts = {}) {
  const cfg = await ttsConfig(env);
  const provider = cfg.provider;
  if (!provider) return { ok: false, status: 501, error: "Voz natural não configurada" };
  const text = String(b.text || "").replace(/\s+/g, " ").trim().slice(0, 2400);
  if (!text) return { ok: false, status: 400, error: "Texto vazio" };
  const lang = b.lang === "en" ? "en" : b.lang === "es" ? "es" : "pt";
  const gender = b.voice === "male" ? "male" : "female";
  await ensureTtsSchema(env);
  const key = await sha1Hex(`${provider}|${lang}|${gender}|${text}`);
  const hit = opts.noCache ? null : await env.DB.prepare("SELECT b64 FROM tts_cache WHERE k=?").bind(key).first();
  if (hit?.b64) return { ok: true, bytes: b64ToBytes(hit.b64), provider, cached: true };

  const month = new Date().toISOString().slice(0, 7);
  const usageKey = `tts:usage:${month}`;
  const used = (await kvGet(env, usageKey))?.value?.chars || 0;
  if (used + text.length > ttsLimit(env, provider)) return { ok: false, status: 429, error: "Cota mensal da voz natural atingida" };

  let res = provider === "google" ? await googleSynth(env, cfg, text, lang, gender) : await azureSynth(env, cfg, text, lang, gender);
  if (!res.ok && provider === "google" && cfg.azureKey) res = await azureSynth(env, cfg, text, lang, gender);
  if (!res.ok) return { ok: false, status: 502, error: res.error };

  await kvSet(env, usageKey, { chars: used + text.length });
  if (res.b64.length < 1_500_000) {
    try {
      await env.DB.prepare("INSERT OR REPLACE INTO tts_cache (k, b64, created_at) VALUES (?,?,?)").bind(key, res.b64, now()).run();
    } catch (_) {}
  }
  return { ok: true, bytes: b64ToBytes(res.b64), provider, cached: false };
}

async function cleanupTtsCache(env) {
  try {
    await ensureTtsSchema(env);
    await env.DB.prepare("DELETE FROM tts_cache WHERE created_at < ?").bind(now() - 7 * 86400e3).run();
  } catch (_) {}
}

// ---------------------------------------------------------------- Harpia Pro (v0.6 — revisado)

let proSchemaReady = false;

async function ensureProSchema(env) {
  if (proSchemaReady) return;
  const db = env.DB;
  await db.batch([
    db.prepare(`CREATE TABLE IF NOT EXISTS subscribers (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      email TEXT NOT NULL UNIQUE,
      access_code TEXT NOT NULL UNIQUE,
      plan TEXT NOT NULL DEFAULT 'pro',
      status TEXT NOT NULL DEFAULT 'active',
      expires_at INTEGER NOT NULL,
      active_device_id TEXT DEFAULT '',
      device_label TEXT DEFAULT '',
      token_version INTEGER NOT NULL DEFAULT 1,
      device_switch_count INTEGER NOT NULL DEFAULT 0,
      last_device_switch_at INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    )`),
    db.prepare(`CREATE TABLE IF NOT EXISTS pro_posts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      title TEXT NOT NULL,
      body TEXT NOT NULL,
      tag TEXT NOT NULL DEFAULT 'Radar Pro',
      created_at INTEGER NOT NULL
    )`),
  ]);
  try {
    await db.prepare("ALTER TABLE subscribers ADD COLUMN email_digest INTEGER NOT NULL DEFAULT 1").run();
  } catch (_) {}
  try { await db.prepare("ALTER TABLE devices ADD COLUMN interests TEXT DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE devices ADD COLUMN teams TEXT DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE devices ADD COLUMN feature_clicks TEXT DEFAULT '{}'").run(); } catch (_) {}
  try {
    await db.prepare("ALTER TABLE subscribers ADD COLUMN channel TEXT NOT NULL DEFAULT 'stable'").run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS devices (
      device_id TEXT PRIMARY KEY,
      label TEXT DEFAULT '',
      app_version TEXT DEFAULT '',
      channel TEXT NOT NULL DEFAULT 'stable',
      last_seen INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  // v0.16: nome que o cliente informa no app e apelido dado pelo admin
  try { await db.prepare("ALTER TABLE devices ADD COLUMN name TEXT NOT NULL DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE devices ADD COLUMN admin_note TEXT NOT NULL DEFAULT ''").run(); } catch (_) {}
  proSchemaReady = true;
}

const DEFAULT_PRO_CONFIG = {
  free_max_alerts: 2,
  free_max_teams: 1,
  free_max_offline: 5,
  free_max_cities: 1,
  ads_enabled: false,
  pro_max_cities: 5,
  pro_long_periods: false,
  pro_extra_indices: false,
  auto_briefing_enabled: true,
  store_mode: "invite_only",
  monthly_product_id: "harpia_pro_mensal",
  annual_product_id: "harpia_pro_anual",
  monthly_price_label: "R$ 9,90",
  annual_price_label: "R$ 89,90",
  annual_monthly_equiv: "R$ 7,49",
  annual_savings_pct: 24,
  trial_days: 7,
  highlight_annual: true,
  promo_banner: "",
  // v0.15
  free_max_live_follow: 1,
  free_max_pools: 2,
  free_audio_paragraphs: 4,
  // v0.50 — Tabela dinâmica de planos (Gratuito / Pro / VIP), limites e flags
  vip_monthly_product_id: "harpia_vip_mensal",
  vip_annual_product_id: "harpia_vip_anual",
  vip_monthly_price_label: "R$ 19,90",
  vip_annual_price_label: "R$ 179,90",
  vip_annual_monthly_equiv: "R$ 14,99",
  free_max_exchanges: 2,
  free_max_wallet_assets: 2,
  free_copilot_daily: 3,
  pro_copilot_daily: 15,
  vip_copilot_daily: 50,
  pro_usdt_comparator: true,
  pro_widget_themes: true,
  vip_natural_voice: false,
  pro_extra_benefits: "",
  vip_extra_benefits: "",
};

async function getProConfig(env) {
  const saved = (await kvGet(env, "pro:config"))?.value;
  return { ...DEFAULT_PRO_CONFIG, ...(saved || {}) };
}

async function generateAutoBriefing(env, force = false) {
  await ensureProSchema(env);
  const cfg = await getProConfig(env);
  if (!force && !cfg.auto_briefing_enabled) return null;
  const brt = new Date(Date.now() - 3 * 3600e3);
  const dateTag = `${String(brt.getUTCDate()).padStart(2, "0")}/${String(brt.getUTCMonth() + 1).padStart(2, "0")}`;
  const lastKey = `pro:auto_briefing:${dateTag}`;
  if (!force) {
    const already = await kvGet(env, lastKey);
    if (already) return null;
  }
  const [fin, topNews, matches] = await Promise.all([
    financeData(env),
    queryArticles(env, { limit: 3 }),
    getSportsMatches(env).catch(() => []),
  ]);
  const lines = [];
  const ibov = (fin.quotes || []).find((q) => q.symbol === "IBOV");
  const usd = (fin.quotes || []).find((q) => q.symbol === "USD");
  if (ibov || usd) {
    lines.push("• Mercado hoje: " + [
      ibov ? `Ibovespa ${ibov.display} (${ibov.change >= 0 ? "+" : ""}${ibov.change.toFixed(1)}%)` : "",
      usd ? `Dólar ${usd.display} (${usd.change >= 0 ? "+" : ""}${usd.change.toFixed(1)}%)` : "",
    ].filter(Boolean).join(" | "));
  }
  if ((fin.movers || []).length) {
    const top = fin.movers[0];
    lines.push(`• Destaque B3: ${top.symbol} a ${fmtBRL(top.value, 2)} (${top.change >= 0 ? "+" : ""}${top.change.toFixed(1)}%)`);
  }
  if (topNews.length) {
    lines.push("• Principais manchetes:");
    topNews.forEach((a) => lines.push(`  - ${a.title} (${a.brand || a.source})`));
  }
  if (matches.length) {
    const m = matches[0];
    lines.push(`• Agenda esportiva: ${m.home} x ${m.away} (${m.status_text}${m.broadcast ? " · " + m.broadcast : ""})`);
  }
  const title = `Resumo do Dia · ${dateTag}`;
  const body = lines.join("\n");
  const ins = await env.DB.prepare("INSERT INTO pro_posts (title, body, tag, created_at) VALUES (?, ?, ?, ?) RETURNING id")
    .bind(title, body, "Resumo Automático", now()).first();
  await kvSet(env, lastKey, { id: ins.id, at: now() });
  return { id: ins.id, title, body };
}

async function sendDigestEmails(env, title, body) {
  if (!env.RESEND_API_KEY) return { sent: 0, error: "RESEND_API_KEY não configurada no Worker" };
  const from = env.RESEND_FROM || "Harpia Notícias <onboarding@resend.dev>";
  const { results } = await env.DB.prepare(
    "SELECT email FROM subscribers WHERE status='active' AND expires_at > ? AND email_digest = 1 LIMIT 80"
  ).bind(now()).all();
  let sent = 0;
  for (const row of results || []) {
    try {
      const r = await fetchWithTimeout("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${env.RESEND_API_KEY}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          from,
          to: [row.email],
          subject: `[Harpia Pro] ${title}`,
          text: `${title}\n\n${body}\n\n— Enviado pelo Harpia Notícias Pro`,
        }),
      }, 8000);
      if (r.ok) sent++;
    } catch (_) {}
  }
  return { sent, total: (results || []).length };
}

// 01/01/2100 — "sem vencimento"
const UNLIMITED_EXPIRES = 4102444800000;

function escHtml(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

function downloadPage(downloadUrl) {
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Baixe o Harpia Notícias</title>
<meta property="og:title" content="Harpia Notícias"><meta property="og:description" content="Notícias, placares ao vivo, clima e o resumo do dia em áudio. Grátis.">
<style>body{font-family:system-ui,-apple-system,sans-serif;background:#0d1117;color:#e6e8ec;margin:0;padding:22px;display:flex;justify-content:center}
.card{max-width:420px;width:100%;background:#161b22;border-radius:22px;padding:24px;text-align:center}
h1{font-size:24px;margin:8px 0}.badge{display:inline-block;background:#1f6feb33;color:#79c0ff;border-radius:999px;padding:4px 12px;font-size:12px;font-weight:700}
p{color:#9ba3af;line-height:1.5}.btn{display:block;background:#2563eb;color:#fff;text-decoration:none;font-weight:700;padding:15px;border-radius:14px;margin:18px 0 10px}
ol{text-align:left;color:#c9d1d9;line-height:1.6;padding-left:20px}</style></head><body><div class="card">
<span class="badge">HARPIA NOTÍCIAS</span><h1>📰 Baixe o app</h1>
<p>Notícias, placares ao vivo, clima e o <b>Harpia em 5 minutos</b> para ouvir. Grátis.</p>
<a class="btn" href="${escHtml(downloadUrl)}">⬇️ Baixar o Harpia Notícias</a>
<ol><li>Abra o arquivo baixado e toque em <b>Instalar</b>.</li><li>Se o celular pedir, permita “instalar apps desta fonte”.</li></ol>
</div></body></html>`;
}

// Página de convite (VIP ou bolão): baixa o app, copia o código e abre o app já ativando.
function invitePage({ title, badge, lines, code, deepLink, downloadUrl, ok = true }) {
  const steps = ok ? `
    <ol>
      <li><b>Baixe o app</b> (o código já é copiado sozinho).</li>
      <li>Abra o arquivo baixado e toque em <b>Instalar</b>. Se o celular pedir, permita “instalar apps desta fonte”.</li>
      <li>Volte aqui e toque em <b>Já instalei — ativar</b>. O app abre e ativa sozinho.</li>
    </ol>
    <a class="btn" href="${escHtml(downloadUrl)}" onclick="copyCode()">⬇️ Baixar o Harpia Notícias</a>
    <a class="btn ghost" href="${escHtml(deepLink)}">✅ Já instalei — ativar</a>
    <button type="button" class="btn copy" onclick="copyCode(true)">📋 Copiar código: ${escHtml(code)}</button>
    <input id="codeInput" value="${escHtml(code)}" readonly style="position:fixed;opacity:0;pointer-events:none">
    <p class="muted">Se o botão de ativar não abrir o app: abra o Harpia Notícias — ele encontra o código copiado e pergunta se quer ativar. Ou cole o código em Perfil → Harpia Pro.</p>` : "";
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${escHtml(title)}</title>
<style>body{font-family:system-ui,-apple-system,sans-serif;background:#0d1117;color:#e6e8ec;margin:0;padding:22px;display:flex;justify-content:center}
.card{max-width:440px;width:100%;background:linear-gradient(180deg,#1b2333,#151b27);border-radius:26px;padding:26px;border:1px solid #2a3346;box-shadow:0 10px 40px #0007}
.tag{display:inline-block;background:#e2b85733;color:#e2b857;font-weight:800;padding:5px 12px;border-radius:99px;font-size:12px;letter-spacing:.5px}
h1{font-size:25px;margin:14px 0 6px}p{color:#aeb6c2;line-height:1.55}ol{padding-left:20px;color:#c9d0da;line-height:1.7}
.btn{display:block;text-align:center;background:#e2b857;color:#1b1405;text-decoration:none;font-weight:800;padding:16px;border-radius:16px;margin-top:14px;font-size:16px}
.btn.ghost{background:transparent;color:#e2b857;border:1.5px solid #e2b857}
.btn.copy{width:100%;background:#1e293b;color:#f8fafc;border:1px solid #475569;cursor:pointer;font-size:15px}
.code{margin-top:16px;background:#0d1117;border:1px dashed #3a4558;border-radius:14px;padding:14px;text-align:center;font-size:15px;cursor:pointer}
.code b{letter-spacing:1.5px;color:#fff}.code span{display:block;font-size:11px;color:#7d8796;margin-top:4px}.muted{font-size:12px;color:#7d8796}
#ok{display:none;color:#22c55e;font-weight:700;text-align:center;margin-top:8px}</style></head>
<body><div class="card"><span class="tag">${escHtml(badge)}</span><h1>${escHtml(title)}</h1>${lines.map((l) => `<p>${l}</p>`).join("")}${steps}<div id="ok">Código copiado!</div></div>
<script>function copyCode(show){var c=${JSON.stringify(String(code || ""))};var ok=function(){if(show){var el=document.getElementById('ok');el.style.display='block';el.textContent='✅ Código copiado! Agora cole no app.'}};if(navigator.clipboard&&navigator.clipboard.writeText){navigator.clipboard.writeText(c).then(ok).catch(fallback)}else{fallback()}function fallback(){try{var inp=document.getElementById('codeInput');inp.select();inp.setSelectionRange(0,99);document.execCommand('copy');ok()}catch(e){}}}</script></body></html>`;
}

function generateAccessCode() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  let p1 = "", p2 = "", p3 = "";
  for (let i = 0; i < 4; i++) p1 += alphabet[bytes[i] % alphabet.length];
  for (let i = 4; i < 8; i++) p2 += alphabet[bytes[i] % alphabet.length];
  for (let i = 8; i < 12; i++) p3 += alphabet[bytes[i] % alphabet.length];
  return `HRPA-${p1}-${p2}-${p3}`;
}

function toB64Url(bytes) {
  let s = "";
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function fromB64Url(str) {
  const pad = str.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (str.length % 4)) % 4);
  const bin = atob(pad);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function getProHmacKey(env) {
  const secret = env.PRO_SECRET || env.ADMIN_KEY || "harpia-pro-default-secret";
  return crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"]
  );
}

async function signProToken(env, subId, deviceId, tokenVersion) {
  const payload = JSON.stringify({ sub: subId, dev: deviceId, tv: tokenVersion, iat: now() });
  const pB64 = toB64Url(new TextEncoder().encode(payload));
  const key = await getProHmacKey(env);
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(pB64));
  return `${pB64}.${toB64Url(new Uint8Array(sig))}`;
}

async function verifyProToken(env, token, expectedDeviceId = null) {
  if (!token || typeof token !== "string" || !token.includes(".")) {
    return { valid: false, reason: "MISSING_TOKEN" };
  }
  const [pB64, sB64] = token.split(".");
  if (!pB64 || !sB64) return { valid: false, reason: "MALFORMED_TOKEN" };
  try {
    const key = await getProHmacKey(env);
    const ok = await crypto.subtle.verify("HMAC", key, fromB64Url(sB64), new TextEncoder().encode(pB64));
    if (!ok) return { valid: false, reason: "INVALID_SIGNATURE" };
    const payload = JSON.parse(new TextDecoder().decode(fromB64Url(pB64)));
    if (!payload.sub || !payload.dev) return { valid: false, reason: "INVALID_PAYLOAD" };
    if (expectedDeviceId && payload.dev !== expectedDeviceId) return { valid: false, reason: "DEVICE_MISMATCH" };

    const row = await env.DB.prepare("SELECT * FROM subscribers WHERE id = ?").bind(payload.sub).first();
    if (!row) return { valid: false, reason: "NOT_FOUND" };
    if (row.status !== "active") return { valid: false, reason: "SUSPENDED", subscriber: row };
    if (Number(row.expires_at) <= now()) return { valid: false, reason: "EXPIRED", subscriber: row };
    if (!row.active_device_id || row.active_device_id !== payload.dev || Number(row.token_version) !== Number(payload.tv)) {
      return { valid: false, reason: "SESSION_REVOKED", subscriber: row };
    }
    return { valid: true, subscriber: row };
  } catch (_) {
    return { valid: false, reason: "VERIFY_ERROR" };
  }
}

function subEffectiveStatus(row) {
  if (row.status === "suspended") return "suspended";
  if (Number(row.expires_at) <= now()) return "expired";
  return "active";
}

async function checkRateLimit(env, ip) {
  const key = `rl:pro:${ip || "unknown"}`;
  const rec = (await kvGet(env, key))?.value;
  const windowMs = 15 * 60e3;
  if (rec && now() - rec.start < windowMs) {
    if (rec.count >= 8) return false;
    await kvSet(env, key, { start: rec.start, count: rec.count + 1 });
    return true;
  }
  await kvSet(env, key, { start: now(), count: 1 });
  return true;
}

async function handleProPublic(env, request, url, path) {
  const privateHeaders = { "Cache-Control": "private, no-store", Vary: "X-Pro-Token" };
  await ensureProSchema(env);

  if (path === "/api/pro/activate" && request.method === "POST") {
    const ip = request.headers.get("CF-Connecting-IP") || "anon";
    const allowed = await checkRateLimit(env, ip);
    if (!allowed) return json({ ok: false, error: "Muitas tentativas. Aguarde alguns minutos." }, 429, privateHeaders);

    const b = await readBody(request);
    const identifier = String(b.identifier || "").replace(/[\s\u200B-\u200D\uFEFF]+/g, "").trim();
    const deviceId = String(b.device_id || "").trim();
    const deviceLabel = String(b.device_label || "Android").trim().slice(0, 80);
    if (!identifier || !deviceId) return json({ ok: false, error: "Informe o e-mail ou código de acesso." }, 400, privateHeaders);

    const sub = await env.DB.prepare(
      "SELECT * FROM subscribers WHERE TRIM(LOWER(email)) = LOWER(?) OR TRIM(UPPER(access_code)) = UPPER(?) LIMIT 1"
    ).bind(identifier, identifier).first();

    if (!sub) return json({ ok: false, error: "E-mail ou código inválido." }, 401, privateHeaders);
    if (sub.status !== "active") return json({ ok: false, error: "Assinatura suspensa. Fale com o suporte." }, 403, privateHeaders);
    if (Number(sub.expires_at) <= now()) {
      return json({ ok: false, error: "Assinatura vencida. Renove para reativar.", expired: true, expires_at: Number(sub.expires_at) }, 403, privateHeaders);
    }

    const switching = Boolean(sub.active_device_id && sub.active_device_id !== deviceId);
    let switchCount = Number(sub.device_switch_count || 0);
    let lastSwitch = Number(sub.last_device_switch_at || 0);
    if (now() - lastSwitch > 30 * 86400e3) switchCount = 0;

    if (switching && switchCount >= 3) {
      return json(
        { ok: false, error: "Limite de trocas de aparelho no mês atingido. Peça liberação no suporte.", reason: "SWITCH_LIMIT_REACHED" },
        403,
        privateHeaders
      );
    }

    const newTv = switching ? Number(sub.token_version || 1) + 1 : Number(sub.token_version || 1);
    const newSwitchCount = switching ? switchCount + 1 : switchCount;
    const newLastSwitch = switching ? now() : lastSwitch;

    await env.DB.prepare(
      "UPDATE subscribers SET active_device_id=?, device_label=?, token_version=?, device_switch_count=?, last_device_switch_at=?, updated_at=? WHERE id=?"
    ).bind(deviceId, deviceLabel, newTv, newSwitchCount, newLastSwitch, now(), sub.id).run();

    const token = await signProToken(env, sub.id, deviceId, newTv);
    return json({
      ok: true,
      active: true,
      token,
      email: sub.email,
      plan: sub.plan,
      expires_at: Number(sub.expires_at),
      server_now: now(),
      replaced_previous_device: switching,
    }, 200, privateHeaders);
  }

  if (path === "/api/pro/status" && request.method === "GET") {
    const token = url.searchParams.get("token") || request.headers.get("X-Pro-Token") || "";
    const deviceId = url.searchParams.get("device_id") || null;
    const check = await verifyProToken(env, token, deviceId);
    if (!check.valid) {
      return json({ active: false, reason: check.reason, server_now: now() }, 200, privateHeaders);
    }
    return json({
      active: true,
      email: check.subscriber.email,
      plan: check.subscriber.plan,
      expires_at: Number(check.subscriber.expires_at),
      server_now: now(),
    }, 200, privateHeaders);
  }

  if (path === "/api/pro/posts" && request.method === "GET") {
    const token = request.headers.get("X-Pro-Token") || "";
    const check = token ? await verifyProToken(env, token) : { valid: false, reason: "MISSING_TOKEN" };
    const isPro = check.valid;
    const { results } = await env.DB.prepare("SELECT id, title, body, tag, created_at FROM pro_posts ORDER BY created_at DESC LIMIT 40").all();
    const posts = (results || []).map((p) => ({
      id: p.id,
      title: p.title,
      tag: p.tag,
      created_at: p.created_at,
      locked: !isPro,
      preview: String(p.body || "").slice(0, 140),
      body: isPro ? p.body : "",
    }));
    return json({ is_pro: isPro, reason: isPro ? null : check.reason, posts }, 200, privateHeaders);
  }

  if (path === "/api/pro/config" && request.method === "GET") {
    return json(await getProConfig(env), 200, { "Cache-Control": "public, max-age=60" });
  }

  if (path === "/api/pro/email-pref" && request.method === "POST") {
    const token = request.headers.get("X-Pro-Token") || "";
    const check = await verifyProToken(env, token);
    if (!check.valid) return json({ ok: false, error: "Sessão Pro inválida" }, 401, privateHeaders);
    const b = await readBody(request);
    const on = b.enabled !== false ? 1 : 0;
    await env.DB.prepare("UPDATE subscribers SET email_digest=?, updated_at=? WHERE id=?").bind(on, now(), check.subscriber.id).run();
    return json({ ok: true, email_digest: !!on }, 200, privateHeaders);
  }

  if (path === "/api/pro/delete-account" && request.method === "POST") {
    const token = request.headers.get("X-Pro-Token") || "";
    const check = await verifyProToken(env, token);
    if (!check.valid) return json({ ok: false, error: "Sessão Pro inválida" }, 401, privateHeaders);
    await env.DB.prepare("DELETE FROM subscribers WHERE id=?").bind(check.subscriber.id).run();
    return json({ ok: true }, 200, privateHeaders);
  }

  return null;
}

async function handleProAdmin(env, request, path) {
  await ensureProSchema(env);
  const m = request.method;

  if (path === "/admin/subscribers" && m === "GET") {
    const { results } = await env.DB.prepare("SELECT * FROM subscribers ORDER BY updated_at DESC LIMIT 200").all();
    return json({ subscribers: (results || []).map((r) => ({ ...r, effective_status: subEffectiveStatus(r) })) });
  }

  if (path === "/admin/subscribers" && m === "POST") {
    const b = await readBody(request);
    const email = String(b.email || "").trim().toLowerCase();
    // v0.17: dias = 0 (ou unlimited) → VIP sem vencimento
    const unlimited = b.unlimited === true || String(b.days) === "0";
    const days = Math.max(1, parseInt(b.days ?? 30, 10) || 30);
    const plan = b.plan === "vip" ? "vip" : "pro";
    const channel = b.channel === "alpha" || b.channel === "beta" ? b.channel : "stable";
    if (!email || !email.includes("@")) return err("E-mail inválido");
    const t = now();
    const existing = await env.DB.prepare("SELECT * FROM subscribers WHERE LOWER(email)=LOWER(?)").bind(email).first();
    if (existing) {
      const base = Number(existing.expires_at) > t ? Number(existing.expires_at) : t;
      const newExp = unlimited ? UNLIMITED_EXPIRES : Math.min(UNLIMITED_EXPIRES, base + days * 86400e3);
      await env.DB.prepare("UPDATE subscribers SET status='active', plan=?, expires_at=?, updated_at=? WHERE id=?").bind(plan, newExp, t, existing.id).run();
      const upd = await env.DB.prepare("SELECT * FROM subscribers WHERE id=?").bind(existing.id).first();
      return json({ renewed: true, subscriber: { ...upd, effective_status: subEffectiveStatus(upd) } });
    }
    const code = generateAccessCode();
    const exp = unlimited ? UNLIMITED_EXPIRES : t + days * 86400e3;
    const ins = await env.DB.prepare(
      "INSERT INTO subscribers (email, access_code, plan, status, expires_at, channel, created_at, updated_at) VALUES (?, ?, ?, 'active', ?, ?, ?, ?) RETURNING id"
    ).bind(email, code, plan, exp, channel, t, t).first();
    const created = await env.DB.prepare("SELECT * FROM subscribers WHERE id=?").bind(ins.id).first();
    return json({ renewed: false, subscriber: { ...created, effective_status: subEffectiveStatus(created) } }, 201);
  }

  const sm = path.match(/^\/admin\/subscribers\/(\d+)$/);
  if (sm) {
    const id = Number(sm[1]);
    if (m === "DELETE") {
      await env.DB.prepare("DELETE FROM subscribers WHERE id=?").bind(id).run();
      return json({ ok: true });
    }
    if (m === "PUT") {
      const cur = await env.DB.prepare("SELECT * FROM subscribers WHERE id=?").bind(id).first();
      if (!cur) return err("Assinante não encontrado", 404);
      const b = await readBody(request);
      const t = now();
      let status = cur.status;
      let exp = Number(cur.expires_at);
      let devId = cur.active_device_id;
      let devLabel = cur.device_label;
      let tv = Number(cur.token_version || 1);
      let sc = Number(cur.device_switch_count || 0);
      let ch = cur.channel || "stable";

      if (b.action === "suspend") { status = "suspended"; tv++; }
      if (b.action === "activate") { status = "active"; }
      if (b.action === "renew") {
        const days = Math.max(1, parseInt(b.days ?? 30, 10) || 30);
        if (exp < UNLIMITED_EXPIRES) exp = Math.min(UNLIMITED_EXPIRES, (exp > t ? exp : t) + days * 86400e3);
        status = "active";
      }
      if (b.action === "unlimited") {
        exp = UNLIMITED_EXPIRES;
        status = "active";
      }
      if (b.action === "reset_device") {
        devId = "";
        devLabel = "";
        tv++;
        sc = 0;
      }
      if (b.action === "set_channel") {
        ch = b.channel === "alpha" || b.channel === "beta" ? b.channel : "stable";
        if (devId) {
          await env.DB.prepare("UPDATE devices SET channel=? WHERE device_id=?").bind(ch, devId).run();
        }
      }

      await env.DB.prepare(
        "UPDATE subscribers SET status=?, expires_at=?, active_device_id=?, device_label=?, token_version=?, device_switch_count=?, channel=?, updated_at=? WHERE id=?"
      ).bind(status, exp, devId, devLabel, tv, sc, ch, t, id).run();
      const upd = await env.DB.prepare("SELECT * FROM subscribers WHERE id=?").bind(id).first();
      return json({ subscriber: { ...upd, effective_status: subEffectiveStatus(upd) } });
    }
  }

  if (path === "/admin/pro/posts" && m === "GET") {
    const { results } = await env.DB.prepare("SELECT * FROM pro_posts ORDER BY created_at DESC LIMIT 60").all();
    return json({ posts: results || [] });
  }

  if (path === "/admin/pro/posts" && m === "POST") {
    const b = await readBody(request);
    const title = String(b.title || "").trim().slice(0, 160);
    const body = String(b.body || "").trim().slice(0, 8000);
    const tag = String(b.tag || "Radar Pro").trim().slice(0, 40);
    if (!title || !body) return err("Título e conteúdo são obrigatórios");
    const ins = await env.DB.prepare("INSERT INTO pro_posts (title, body, tag, created_at) VALUES (?, ?, ?, ?) RETURNING id")
      .bind(title, body, tag, now()).first();
    const created = await env.DB.prepare("SELECT * FROM pro_posts WHERE id=?").bind(ins.id).first();
    return json({ post: created }, 201);
  }

  const pm = path.match(/^\/admin\/pro\/posts\/(\d+)$/);
  if (pm && m === "DELETE") {
    await env.DB.prepare("DELETE FROM pro_posts WHERE id=?").bind(Number(pm[1])).run();
    return json({ ok: true });
  }

  if (path === "/admin/pro/config" && m === "GET") {
    return json(await getProConfig(env));
  }

  if (path === "/admin/pro/config" && m === "POST") {
    const b = await readBody(request);
    const cur = await getProConfig(env);
    const mode = b.store_mode === "active_plans" ? "active_plans" : (b.store_mode === "invite_only" ? "invite_only" : cur.store_mode);
    const next = {
      free_max_alerts: Math.max(0, Number(b.free_max_alerts ?? cur.free_max_alerts)),
      free_max_teams: Math.max(0, Number(b.free_max_teams ?? cur.free_max_teams)),
      free_max_offline: Math.max(0, Number(b.free_max_offline ?? cur.free_max_offline)),
      free_max_cities: Math.max(0, Number(b.free_max_cities ?? cur.free_max_cities ?? 1)),
      pro_max_cities: Math.max(1, Number(b.pro_max_cities ?? cur.pro_max_cities ?? 5)),
      pro_long_periods: Boolean(b.pro_long_periods ?? cur.pro_long_periods),
      pro_extra_indices: Boolean(b.pro_extra_indices ?? cur.pro_extra_indices),
      auto_briefing_enabled: Boolean(b.auto_briefing_enabled ?? cur.auto_briefing_enabled),
      store_mode: mode,
      monthly_product_id: String(b.monthly_product_id ?? cur.monthly_product_id).trim() || "harpia_pro_mensal",
      annual_product_id: String(b.annual_product_id ?? cur.annual_product_id).trim() || "harpia_pro_anual",
      monthly_price_label: String(b.monthly_price_label ?? cur.monthly_price_label).trim() || "R$ 9,90",
      annual_price_label: String(b.annual_price_label ?? cur.annual_price_label).trim() || "R$ 89,90",
      annual_monthly_equiv: String(b.annual_monthly_equiv ?? cur.annual_monthly_equiv).trim() || "R$ 7,49",
      annual_savings_pct: Math.max(0, Math.min(90, Number(b.annual_savings_pct ?? cur.annual_savings_pct))),
      trial_days: Math.max(0, Math.min(60, Number(b.trial_days ?? cur.trial_days))),
      highlight_annual: Boolean(b.highlight_annual ?? cur.highlight_annual),
      promo_banner: String(b.promo_banner ?? cur.promo_banner).trim().slice(0, 80),
      free_max_live_follow: Math.max(1, Math.min(5, Number(b.free_max_live_follow ?? cur.free_max_live_follow))),
      free_max_pools: Math.max(1, Math.min(50, Number(b.free_max_pools ?? cur.free_max_pools))),
      free_audio_paragraphs: Math.max(2, Math.min(20, Number(b.free_audio_paragraphs ?? cur.free_audio_paragraphs))),
      // v0.50 — Tabela de Planos, Limites e Recursos
      vip_monthly_product_id: String(b.vip_monthly_product_id ?? cur.vip_monthly_product_id ?? "harpia_vip_mensal").trim() || "harpia_vip_mensal",
      vip_annual_product_id: String(b.vip_annual_product_id ?? cur.vip_annual_product_id ?? "harpia_vip_anual").trim() || "harpia_vip_anual",
      vip_monthly_price_label: String(b.vip_monthly_price_label ?? cur.vip_monthly_price_label ?? "R$ 19,90").trim() || "R$ 19,90",
      vip_annual_price_label: String(b.vip_annual_price_label ?? cur.vip_annual_price_label ?? "R$ 179,90").trim() || "R$ 179,90",
      vip_annual_monthly_equiv: String(b.vip_annual_monthly_equiv ?? cur.vip_annual_monthly_equiv ?? "R$ 14,99").trim() || "R$ 14,99",
      free_max_exchanges: Math.max(1, Math.min(10, Number(b.free_max_exchanges ?? cur.free_max_exchanges ?? 2))),
      free_max_wallet_assets: Math.max(0, Math.min(50, Number(b.free_max_wallet_assets ?? cur.free_max_wallet_assets ?? 2))),
      free_copilot_daily: Math.max(0, Math.min(50, Number(b.free_copilot_daily ?? cur.free_copilot_daily ?? 3))),
      pro_copilot_daily: Math.max(0, Math.min(200, Number(b.pro_copilot_daily ?? cur.pro_copilot_daily ?? 15))),
      vip_copilot_daily: Math.max(1, Math.min(500, Number(b.vip_copilot_daily ?? cur.vip_copilot_daily ?? 50))),
      pro_usdt_comparator: Boolean(b.pro_usdt_comparator ?? cur.pro_usdt_comparator ?? true),
      pro_widget_themes: Boolean(b.pro_widget_themes ?? cur.pro_widget_themes ?? true),
      vip_natural_voice: Boolean(b.vip_natural_voice ?? cur.vip_natural_voice ?? false),
      pro_extra_benefits: String(b.pro_extra_benefits ?? cur.pro_extra_benefits ?? "").trim().slice(0, 600),
      vip_extra_benefits: String(b.vip_extra_benefits ?? cur.vip_extra_benefits ?? "").trim().slice(0, 600),
    };
    await kvSet(env, "pro:config", next);
    return json({ ok: true, config: next });
  }

  if (path === "/admin/pro/briefing" && m === "POST") {
    const created = await generateAutoBriefing(env, true);
    return json({ ok: true, post: created });
  }

  if (path === "/admin/pro/send-digest" && m === "POST") {
    const latest = await env.DB.prepare("SELECT title, body FROM pro_posts ORDER BY created_at DESC LIMIT 1").first();
    if (!latest) return err("Nenhum boletim publicado para enviar");
    const res = await sendDigestEmails(env, latest.title, latest.body);
    return json({ ok: !res.error, ...res });
  }

  return null;
}


// ---------------------------------------------------------------- Mercado Pago Webhook (Pix / Assinaturas)

async function verifyMpSignature(request, dataId, secret) {
  if (!secret) return true;
  const xSig = request.headers.get("x-signature") || "";
  const reqId = request.headers.get("x-request-id") || "";
  let ts = "";
  let v1 = "";
  for (const part of xSig.split(",")) {
    const [k, v] = part.split("=").map((s) => (s || "").trim());
    if (k === "ts") ts = v;
    if (k === "v1") v1 = v;
  }
  if (!ts || !v1) return false;
  const manifest = `id:${dataId};request-id:${reqId};ts:${ts};`;
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sigBuf = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(manifest));
  const hex = Array.from(new Uint8Array(sigBuf)).map((b) => b.toString(16).padStart(2, "0")).join("");
  return hex === v1.toLowerCase();
}

async function sendProWelcomeEmail(env, email, code, expiresAt, renewed) {
  if (!env.RESEND_API_KEY || !email) return false;
  const from = env.RESEND_FROM || "Harpia Notícias <onboarding@resend.dev>";
  const expDate = new Date(expiresAt - 3 * 3600e3);
  const expStr = `${String(expDate.getUTCDate()).padStart(2, "0")}/${String(expDate.getUTCMonth() + 1).padStart(2, "0")}/${expDate.getUTCFullYear()}`;
  const subject = renewed ? "Sua assinatura Harpia Pro foi renovada!" : "Bem-vindo ao Harpia Pro — Seu código de acesso";
  const text = [
    renewed ? "Pagamento confirmado! Sua assinatura Harpia Pro foi renovada." : "Pagamento confirmado! Obrigado por assinar o Harpia Notícias Pro.",
    "",
    `Seu código de acesso: ${code}`,
    `E-mail cadastrado: ${email}`,
    `Válido até: ${expStr}`,
    "",
    "Como ativar no aplicativo:",
    "1. Abra o Harpia Notícias no seu Android.",
    "2. Toque no botão do plano no topo da tela Início (ou em Perfil > Harpia Pro).",
    "3. Toque em 'Ativar / Restaurar assinatura' e informe seu e-mail ou código acima.",
    "",
    "Se trocar de celular no futuro, basta usar o mesmo e-mail ou código no aparelho novo.",
  ].join("\n");
  try {
    const r = await fetchWithTimeout("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${env.RESEND_API_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ from, to: [email], subject, text }),
    }, 8000);
    return r.ok;
  } catch (_) {
    return false;
  }
}

async function provisionProSubscriber(env, email, days = 30, plan = "pro") {
  await ensureProSchema(env);
  const cleanEmail = String(email || "").trim().toLowerCase();
  const t = now();
  const existing = await env.DB.prepare("SELECT * FROM subscribers WHERE LOWER(email)=LOWER(?)").bind(cleanEmail).first();
  if (existing) {
    const base = Number(existing.expires_at) > t ? Number(existing.expires_at) : t;
    const newExp = base + days * 86400e3;
    await env.DB.prepare("UPDATE subscribers SET status='active', plan=?, expires_at=?, updated_at=? WHERE id=?")
      .bind(plan, newExp, t, existing.id).run();
    return { renewed: true, email: cleanEmail, access_code: existing.access_code, expires_at: newExp };
  }
  const code = generateAccessCode();
  const exp = t + days * 86400e3;
  await env.DB.prepare(
    "INSERT INTO subscribers (email, access_code, plan, status, expires_at, created_at, updated_at) VALUES (?, ?, ?, 'active', ?, ?, ?)"
  ).bind(cleanEmail, code, plan, exp, t, t).run();
  return { renewed: false, email: cleanEmail, access_code: code, expires_at: exp };
}

async function handleMercadoPagoWebhook(env, request, url) {
  if (!env.MP_ACCESS_TOKEN) return err("MP_ACCESS_TOKEN não configurado no Worker", 500);
  const body = await readBody(request);
  const type = String(body.type || body.topic || url.searchParams.get("type") || url.searchParams.get("topic") || "").toLowerCase();
  const dataId = String(body.data?.id || body.id || url.searchParams.get("data.id") || url.searchParams.get("id") || "").trim();
  if (!dataId) return json({ ok: true, ignored: "missing_id" });

  const sigOk = await verifyMpSignature(request, dataId, env.MP_WEBHOOK_SECRET);
  if (!sigOk) return err("Assinatura Mercado Pago inválida", 401);

  const idempKey = `mp:done:${type || "pay"}:${dataId}`;
  if (await kvGet(env, idempKey)) return json({ ok: true, already_processed: true });

  let email = "";
  let approved = false;
  let days = 30;

  if (type.includes("preapproval") || type.includes("subscription")) {
    const r = await fetchWithTimeout(`https://api.mercadopago.com/preapproval/${encodeURIComponent(dataId)}`, {
      headers: { Authorization: `Bearer ${env.MP_ACCESS_TOKEN}` },
    }, 10000);
    if (!r.ok) return json({ ok: false, mp_status: r.status }, 200);
    const sub = await r.json();
    approved = sub.status === "authorized";
    email = sub.payer_email || sub.external_reference || "";
    if (sub.auto_recurring?.frequency_type === "months") {
      days = Math.max(30, Number(sub.auto_recurring?.frequency || 1) * 30);
    }
  } else {
    const r = await fetchWithTimeout(`https://api.mercadopago.com/v1/payments/${encodeURIComponent(dataId)}`, {
      headers: { Authorization: `Bearer ${env.MP_ACCESS_TOKEN}` },
    }, 10000);
    if (!r.ok) return json({ ok: false, mp_status: r.status }, 200);
    const pay = await r.json();
    approved = pay.status === "approved";
    email = pay.metadata?.email || pay.payer?.email || (String(pay.external_reference || "").includes("@") ? pay.external_reference : "");
    if (Number(pay.metadata?.days) > 0) days = Number(pay.metadata.days);
  }

  if (!approved || !email || !email.includes("@")) {
    return json({ ok: true, ignored: approved ? "missing_email" : "not_approved" });
  }

  const prov = await provisionProSubscriber(env, email, days, "pro");
  await kvSet(env, idempKey, { email: prov.email, at: now() });
  const emailSent = await sendProWelcomeEmail(env, prov.email, prov.access_code, prov.expires_at, prov.renewed);
  return json({ ok: true, email: prov.email, renewed: prov.renewed, email_sent: emailSent });
}

// ---------------------------------------------------------------- rotas


function cleanEndpointUrl(v) {
  const s = String(v || "").trim().replace(/\/+$/, "");
  if (!s) return "";
  if (!/^https?:\/\//i.test(s)) return null;
  return s.slice(0, 300);
}

async function getServerRouting(env) {
  const cur = (await kvGet(env, "server:routing"))?.value || {};
  return {
    redirect_url: String(cur.redirect_url || ""),
    bootstrap_url: String(cur.bootstrap_url || ""),
    updated_at: Number(cur.updated_at || 0),
  };
}

async function handlePublic(env, url, path) {
  if (path === "/api/endpoint") {
    const r = await getServerRouting(env);
    return json({ ok: true, version: VERSION, ...r }, 200, { "Cache-Control": "public, max-age=60" });
  }
  if (path === "/api/categories") {
    const { results: actRows } = await env.DB.prepare("SELECT DISTINCT category FROM sources WHERE enabled=1").all();
    const activeCategories = (actRows || []).map((r) => r.category).filter(Boolean);
    return json({ categories: CATEGORIES, active_categories: activeCategories, sports: SPORT_CATEGORIES, finance: FINANCE_CATEGORIES, topics: PUSH_TOPICS });
  }
  if (path === "/api/home") {
    const reqLang = (url.searchParams.get("lang") || "pt").toLowerCase();
    const lang = reqLang === "en" || reqLang === "es" ? reqLang : "pt";
    const [pinned, withImg, latest, fin, weather] = await Promise.all([
      queryArticles(env, { pinnedOnly: true, limit: 5, lang }),
      queryArticles(env, { withImage: true, limit: 10, lang }),
      queryArticles(env, { limit: 25, lang }),
      financeData(env),
      weatherFor(env, url),
    ]);
    const seen = new Set();
    const featured = [];
    for (const a of [...pinned, ...withImg]) {
      if (seen.has(a.id)) continue;
      seen.add(a.id);
      featured.push(a);
      if (featured.length >= 8) break;
    }
    return json(
      { weather, ticker: tickerFrom(fin), featured, latest: latest.filter((a) => !seen.has(a.id)) },
      200,
      { "Cache-Control": "public, max-age=60" }
    );
  }
  if (path === "/api/news") {
    const cat = url.searchParams.get("category");
    const group = url.searchParams.get("group");
    let categories = cat && cat !== "Tudo" ? cat.split(",") : null;
    if (!categories && group === "sports") categories = SPORT_CATEGORIES;
    if (!categories && group === "finance") categories = FINANCE_CATEGORIES;
    const reqLang = (url.searchParams.get("lang") || "pt").toLowerCase();
    const lang = reqLang === "en" || reqLang === "es" ? reqLang : "pt";
    const items = await queryArticles(env, {
      categories,
      q: (url.searchParams.get("q") || "").trim().slice(0, 80) || null,
      limit: url.searchParams.get("limit") || 30,
      before: url.searchParams.get("before"),
      lang,
    });
    return json({ items }, 200, { "Cache-Control": "public, max-age=60" });
  }
  if (path === "/api/news/team") {
    const team = (url.searchParams.get("name") || "").trim().slice(0, 60);
    if (team.length < 2) return json({ items: [] });
    const reqLang = (url.searchParams.get("lang") || "pt").toLowerCase();
    const lang = reqLang === "en" || reqLang === "es" ? reqLang : "pt";
    const cacheKey = `news:team:${lang}:${team.toLowerCase()}:v1`;
    const cached = await kvGet(env, cacheKey);
    if (cached && now() - cached.updated_at < 20 * 60e3) {
      return json({ items: cached.value }, 200, { "Cache-Control": "public, max-age=120" });
    }
    const local = await queryArticles(env, { q: team, limit: 10, lang }).catch(() => []);
    const items = [...local];
    if (items.length < 6) {
      try {
        const suffix = lang === "en" ? "football" : "futebol";
        const hl = lang === "en" ? "en-US" : lang === "es" ? "es-419" : "pt-BR";
        const gl = lang === "en" ? "US" : lang === "es" ? "ES" : "BR";
        const ceid = lang === "en" ? "US:en" : lang === "es" ? "ES:es" : "BR:pt-419";
        const rssUrl = `https://news.google.com/rss/search?q=${encodeURIComponent(team + " " + suffix)}&hl=${hl}&gl=${gl}&ceid=${ceid}`;
        const r = await fetch(rssUrl, { headers: { "User-Agent": "HarpiaNoticias/0.21" } });
        if (r.ok) {
          const xml = await r.text();
          const seen = new Set(items.map((x) => (x.title || "").toLowerCase().slice(0, 48)));
          const blocks = xml.match(/<item[\s\S]*?<\/item>/gi) || [];
          let idx = 0;
          for (const b of blocks) {
            if (items.length >= 12) break;
            const tag = (t) => {
              const m = b.match(new RegExp(`<${t}[^>]*>([\\s\\S]*?)<\/${t}>`, "i"));
              return m ? decodeEntities(m[1].replace(/<!\[CDATA\[|\]\]>/g, "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim()) : "";
            };
            let title = tag("title");
            const link = tag("link");
            const source = tag("source") || "Google News";
            if (source && title.endsWith(" - " + source)) title = title.slice(0, -(" - " + source).length).trim();
            if (!title || !link) continue;
            const keyT = title.toLowerCase().slice(0, 48);
            if (seen.has(keyT)) continue;
            seen.add(keyT);
            const pub = Date.parse(tag("pubDate")) || now();
            items.push({
              id: 9000000 + (idx++),
              title,
              link,
              summary: tag("description").slice(0, 220),
              image: "",
              category: "Esportes",
              published: pub,
              pinned: 0,
              source,
              brand: source,
              color: "#2962FF",
            });
          }
        }
      } catch (_) {}
    }
    await kvSet(env, cacheKey, items);
    return json({ items }, 200, { "Cache-Control": "public, max-age=120" });
  }
  if (path === "/api/currency/history") {
    const sym = (url.searchParams.get("symbol") || "USD").trim().toUpperCase();
    const range = (url.searchParams.get("range") || "today").trim();
    try {
      return json(await getCurrencyHistory(env, sym, range), 200, { "Cache-Control": "public, max-age=60" });
    } catch (e) {
      return err(String(e.message || e), 502);
    }
  }
  if (path === "/api/sports/matches") {
    try {
      const dateParam = (url.searchParams.get("date") || "").trim();
      const items = await getSportsMatches(env, { force: url.searchParams.get("force") === "1", date: /^\d{8}$/.test(dateParam) ? dateParam : "" });
      const anyLive = items.some((x) => x.state === "in");
      return json({ items, live: anyLive, refresh_s: anyLive ? 8 : 120, updated_at: now() }, 200, { "Cache-Control": anyLive ? "no-store" : "public, max-age=30" });
    } catch (_) {
      return json({ items: [] });
    }
  }
  if (path === "/api/sports/match") {
    const slug = url.searchParams.get("league") || "bra.1";
    const id = url.searchParams.get("id") || "";
    const fast = url.searchParams.get("fast") === "1";
    if (!id) return err("ID da partida ausente");
    try {
      if (fast) {
        const lg = SOCCER_LEAGUES.find((x) => x.slug === slug) || { slug, label: slug };
        const board = await getLeagueScoreboard(env, lg);
        const sb = (board?.events || []).find((e) => e.id === String(id)) || null;
        if (sb) {
          return json({
            id: String(id),
            league_slug: slug,
            venue: "",
            state: sb.state || "",
            status_text: sb.status_text || "",
            clock: sb.clock || "",
            home_score: sb.home_score ?? "",
            away_score: sb.away_score ?? "",
            events: (sb.events || []).slice(0, 30),
            stats: [],
            refresh_s: sb.state === "in" ? 3 : 12,
            updated_at: now(),
          }, 200, { "Cache-Control": "no-store" });
        }
      }
      const d = await getMatchDetail(env, slug, id);
      return json(d, 200, { "Cache-Control": d.state === "in" ? "no-store" : "public, max-age=30" });
    } catch (e) {
      return json({ id, league_slug: slug, venue: "", events: [], stats: [] });
    }
  }
  if (path === "/api/sports/standings") {
    const slug = url.searchParams.get("league") || "bra.1";
    const legacy = SOCCER_LEAGUES.map((x) => ({ slug: x.slug, label: x.label }));
    try {
      const data = await getLeagueStandings(env, slug);
      return json({ ...data, leagues: legacy, catalog: standingsCatalogPublic() }, 200, { "Cache-Control": data.live ? "no-store" : "public, max-age=300" });
    } catch (_) {
      return json({ league: slug, label: "", rows: [], zones: [], leagues: legacy, catalog: standingsCatalogPublic() });
    }
  }
  if (path === "/api/sports/team") {
    const name = (url.searchParams.get("name") || "").trim().slice(0, 60);
    if (name.length < 2) return err("Informe o time");
    try {
      const t = await getTeamOverview(env, name);
      return json(t, 200, { "Cache-Control": t.live ? "no-store" : "public, max-age=60" });
    } catch (e) {
      return json({ found: false, query: name, error: String(e.message || e) });
    }
  }
  if (path === "/api/stories") {
    return json({ items: await getStories(env) }, 200, { "Cache-Control": "public, max-age=120" });
  }
  if (path === "/api/daily-audio") {
    return json(await buildDailyAudio(env, url), 200, { "Cache-Control": "no-store" });
  }
  if (path === "/api/radar") {
    // v0.17 — quadros do radar da RainViewer (grátis: só passado, zoom máx. 7, cor Universal Blue). Cache de 2 min.
    const cached = await kvGet(env, "radar:frames:v1");
    if (cached && now() - cached.updated_at < 120e3) return json(cached.value, 200, { "Cache-Control": "public, max-age=60" });
    try {
      const d = await getJson("https://api.rainviewer.com/public/weather-maps.json", 8000);
      const frames = (d?.radar?.past || []).slice(-8).map((f) => ({ time: Number(f.time || 0), path: String(f.path || "") })).filter((f) => f.path);
      const out = { host: d?.host || "https://tilecache.rainviewer.com", frames, max_zoom: 7, color: 2 };
      if (frames.length) await kvSet(env, "radar:frames:v1", out);
      return json(frames.length ? out : (cached?.value || out), 200, { "Cache-Control": "public, max-age=60" });
    } catch (_) {
      return json(cached?.value || { host: "https://tilecache.rainviewer.com", frames: [], max_zoom: 7, color: 2 });
    }
  }
  if (path === "/api/sports/catalog") {
    return json({ catalog: standingsCatalogPublic() }, 200, { "Cache-Control": "public, max-age=3600" });
  }
  if (path === "/api/sports/badges") {
    const badges = await getTeamBadges(env);
    return json({ badges }, 200, { "Cache-Control": "public, max-age=3600" });
  }
  if (path === "/api/sports/teams") {
    const q = (url.searchParams.get("q") || "").trim();
    if (q.length < 2) return json({ results: [] });
    try {
      const d = await getJson(`https://www.thesportsdb.com/api/v1/json/3/searchteams.php?t=${encodeURIComponent(q)}`, 8000);
      const results = (d.teams || [])
        .filter((t) => /soccer/i.test(t.strSport || ""))
        .slice(0, 10)
        .map((t) => ({
          name: t.strTeam,
          league: t.strLeague || t.strCountry || "Futebol",
          badge: t.strBadge || t.strTeamBadge || "",
        }));
      return json({ results });
    } catch (_) {
      return json({ results: [] });
    }
  }
  if (path === "/api/finance/macro") {
    return json(await getMacroIndicators(env), 200, { "Cache-Control": "public, max-age=3600" });
  }
  if (path === "/api/finance/exchange") {
    const exId = (url.searchParams.get("id") || "B3").trim().toUpperCase();
    try {
      return json(await getExchangeBoard(env, exId), 200, { "Cache-Control": "public, max-age=120" });
    } catch (e) {
      return err(String(e.message || e), 502);
    }
  }
  if (path === "/api/finance/search") {
    const q = (url.searchParams.get("q") || "").trim();
    if (q.length < 2) return json({ results: [] });
    try {
      const d = await getJson(`https://query2.finance.yahoo.com/v1/finance/search?q=${encodeURIComponent(q)}&quotesCount=10&newsCount=0`, 8000);
      const results = (d.quotes || [])
        .filter((x) => x.symbol && (x.shortname || x.longname))
        .map((x) => ({
          symbol: x.symbol,
          name: x.shortname || x.longname || x.symbol,
          exchange: x.exchDisp || x.exchange || "",
          type: x.quoteType || "",
        }));
      return json({ results });
    } catch (_) {
      return json({ results: [] });
    }
  }
  if (path === "/api/finance") {
    const extraRaw = (url.searchParams.get("extra") || "").trim();
    const extraSyms = extraRaw ? extraRaw.split(",").map((s) => s.trim()).filter(Boolean).slice(0, 10) : [];
    const reqLang = (url.searchParams.get("lang") || "pt").toLowerCase();
    const lang = reqLang === "en" || reqLang === "es" ? reqLang : "pt";
    const [fin, news] = await Promise.all([financeData(env), queryArticles(env, { categories: FINANCE_CATEGORIES, limit: 20, lang })]);
    const have = new Set(fin.quotes.map((q) => q.symbol));
    const toFetch = extraSyms.filter((s) => !have.has(s));
    if (toFetch.length) {
      const res = await Promise.allSettled(toFetch.map(async (s) => {
        const y = await getJson(`https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(s)}?range=5d&interval=1d`, 8000);
        const r = y.chart?.result?.[0];
        const m = r?.meta;
        if (!m?.regularMarketPrice) return null;
        const prev = m.chartPreviousClose || m.previousClose || m.regularMarketPrice;
        const pts = (r?.indicators?.quote?.[0]?.close || []).filter((v) => Number.isFinite(v));
        const cur = m.currency === "BRL" ? fmtBRL(m.regularMarketPrice, 2) : (m.instrumentType === "INDEX" ? fmtPts(m.regularMarketPrice) : `${m.currency || ""} ${Number(m.regularMarketPrice).toFixed(2)}`.trim());
        return {
          symbol: s,
          name: m.shortName || m.symbol || s,
          value: m.regularMarketPrice,
          display: cur,
          change: ((m.regularMarketPrice - prev) / prev) * 100,
          points: pts,
        };
      }));
      res.forEach((r) => { if (r.status === "fulfilled" && r.value) fin.quotes.push(r.value); });
    }
    return json({ ...fin, news }, 200, { "Cache-Control": "public, max-age=60" });
  }
  if (path === "/api/geocode") {
    const q = (url.searchParams.get("q") || "").trim();
    if (q.length < 2) return json({ results: [] });
    try {
      const d = await getJson(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=6&language=pt&format=json`, 8000);
      const results = (d.results || []).map((r) => ({
        name: r.name,
        state: r.admin1 || "",
        country: r.country_code || "",
        lat: r.latitude,
        lon: r.longitude,
      }));
      return json({ results });
    } catch (_) {
      return json({ results: [] });
    }
  }
  if (path === "/api/weather") {
    const w = await weatherFor(env, url);
    return w ? json(w) : err("Clima indisponível", 503);
  }
  if (path === "/api/article") {
    const targetUrl = (url.searchParams.get("url") || "").trim();
    if (!/^https?:\/\//i.test(targetUrl)) return err("URL inválida");
    try {
      return json(await readArticle(env, targetUrl));
    } catch (e) {
      return json({ url: targetUrl, title: "", image: "", author: "", paragraphs: [], paywall: true, error: String(e.message || e) });
    }
  }
  if (path === "/api/update") {
    const target = url.searchParams.get("target") === "admin" ? "admin" : "app";
    let rawCh = (url.searchParams.get("channel") || "").toLowerCase();
    const devId = (url.searchParams.get("device_id") || "").trim();
    if (devId && target === "app") {
      try {
        await ensureProSchema(env);
        // v0.46 D1-opt: /api/update faz apenas leitura de canal (registro/ping fica exclusivo em /api/device/ping)
        if (!rawCh) {
          const dRow = await env.DB.prepare("SELECT channel FROM devices WHERE device_id=? LIMIT 1").bind(devId).first();
          if (dRow?.channel) rawCh = String(dRow.channel).toLowerCase();
        }
        if (!rawCh) {
          const sub = await env.DB.prepare("SELECT channel FROM subscribers WHERE active_device_id=? LIMIT 1").bind(devId).first();
          if (sub?.channel) rawCh = String(sub.channel).toLowerCase();
        }
      } catch (_) {}
    }
    const reqChannel = rawCh === "alpha" || rawCh === "beta" ? rawCh : "stable";
    // v0.13 — o app Admin puxa SEMPRE a versão mais nova de qualquer canal (alpha/beta/lançamento).
    // O cliente continua respeitando o canal do aparelho/assinante.
    const channelsToCheck = target === "admin" || reqChannel === "alpha"
      ? ["alpha", "beta", "stable"]
      : reqChannel === "beta" ? ["beta", "stable"] : ["stable"];
    const fetched = await Promise.all(channelsToCheck.map((ch) => kvGet(env, `release:${target}:${ch}`)));
    let best = null;
    let bestCh = "stable";
    fetched.forEach((entry, idx) => {
      const v = entry?.value;
      if (v && Number(v.version_code || 0) > Number(best?.version_code || 0)) {
        best = v;
        bestCh = channelsToCheck[idx];
      }
    });
    if (!best && reqChannel === "stable") {
      // Fallback: se o canal Lançamento ainda não tiver build publicada, entrega a mais recente de beta/alpha
      const fb = await Promise.all(["beta", "alpha"].map((ch) => kvGet(env, `release:${target}:${ch}`)));
      fb.forEach((entry, idx) => {
        const v = entry?.value;
        if (v && Number(v.version_code || 0) > Number(best?.version_code || 0)) {
          best = v;
          bestCh = idx === 0 ? "beta" : "alpha";
        }
      });
    }
    if (!best) {
      best = (await kvGet(env, `release:${target}`))?.value || null;
      bestCh = "stable";
    }
    if (!best) return json({ target, channel: reqChannel, version_code: 0, version_name: "", notes: "", download_url: "" });
    const forceRec = target === "app" ? (await kvGet(env, "release:force_update:app"))?.value : null;
    return json({
      target,
      channel: bestCh,
      version_code: Number(best.version_code || 0),
      version_name: best.version_name || "",
      notes: best.notes || "",
      download_url: `${url.origin}/api/download/${target}?channel=${bestCh}`,
      updated_at: best.updated_at || 0,
      force_update: Boolean(forceRec?.enabled),
    });
  }
  const dlMatch = path.match(/^\/api\/download\/(app|admin)$/);
  if (dlMatch) {
    const target = dlMatch[1];
    const rawCh = (url.searchParams.get("channel") || "stable").toLowerCase();
    const ch = rawCh === "alpha" || rawCh === "beta" ? rawCh : "stable";
    const r2Key = ch === "stable" ? `harpia-noticias-${target}.apk` : `harpia-noticias-${target}-${ch}.apk`;
    if (env.RELEASES_BUCKET) {
      const obj = (await env.RELEASES_BUCKET.get(r2Key)) || (ch === "stable" ? null : await env.RELEASES_BUCKET.get(`harpia-noticias-${target}.apk`));
      if (obj) {
        return new Response(obj.body, {
          headers: {
            "Content-Type": "application/vnd.android.package-archive",
            "Content-Disposition": `attachment; filename="${r2Key}"`,
            ...CORS,
          },
        });
      }
    }
    const chRel = (await kvGet(env, `release:${target}:${ch}`))?.value || null;
    const stRel = (await kvGet(env, `release:${target}:stable`))?.value || (await kvGet(env, `release:${target}`))?.value || null;
    const rel = (chRel && (!stRel || Number(chRel.version_code || 0) >= Number(stRel.version_code || 0))) ? chRel : (stRel || chRel);
    if (!rel || (!rel.asset_api_url && !rel.download_url)) return err("Release não encontrada", 404);
    if (env.GITHUB_TOKEN && rel.asset_api_url) {
      const gh = await fetch(rel.asset_api_url, {
        headers: {
          Authorization: `Bearer ${env.GITHUB_TOKEN}`,
          Accept: "application/octet-stream",
          "User-Agent": "HarpiaNoticias-Worker",
        },
        redirect: "follow",
      });
      if (!gh.ok) return err(`Erro ao baixar release (${gh.status})`, 502);
      return new Response(gh.body, {
        headers: {
          "Content-Type": "application/vnd.android.package-archive",
          "Content-Disposition": `attachment; filename="${r2Key}"`,
          ...CORS,
        },
      });
    }
    return Response.redirect(rel.download_url, 302);
  }
  if (path === "/api/push") {
    const since = Number(url.searchParams.get("since") || 0);
    const latest = await env.DB.prepare("SELECT COALESCE(MAX(id),0) AS id FROM pushes").first();
    const { results } = await env.DB.prepare(
      "SELECT id,title,body,topic,link,created_at FROM pushes WHERE id > ? AND created_at > ? ORDER BY id ASC LIMIT 20"
    )
      .bind(since, now() - 2 * 86400e3)
      .all();
    return json({ latest_id: latest?.id || 0, items: results });
  }
  if (path === "/" || path === "/api") {
    return json({ name: "Harpia Notícias Worker", version: VERSION, ok: true });
  }
  return null;
}

async function readBody(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

async function adminStatus(env) {
  const [rss, finance, weather, errors, counts] = await Promise.all([
    kvGet(env, "job:rss"),
    kvGet(env, "job:finance"),
    kvGet(env, "job:weather"),
    kvGet(env, "rss:errors"),
    env.DB.prepare(
      `SELECT (SELECT COUNT(*) FROM articles) AS articles, (SELECT COUNT(*) FROM articles WHERE pinned=1) AS pinned,
              (SELECT COUNT(*) FROM sources) AS sources, (SELECT COUNT(*) FROM sources WHERE enabled=1) AS enabled,
              (SELECT COUNT(*) FROM pushes) AS pushes, (SELECT COUNT(*) FROM kv) AS kv,
              (SELECT COUNT(*) FROM finance_history) AS history`
    ).first(),
  ]);
  const job = (j) => j?.value || { ok: false, message: "Ainda não executado", last_run: 0, last_ok: 0 };
  return {
    version: VERSION,
    server_time: now(),
    jobs: { rss: job(rss), finance: job(finance), weather: job(weather) },
    rss_errors: errors?.value || [],
    cache: {
      items: (counts.articles || 0) + (counts.kv || 0) + (counts.history || 0),
      articles: counts.articles,
      pinned: counts.pinned,
      sources: counts.sources,
      enabled_sources: counts.enabled,
      pushes: counts.pushes,
    },
  };
}

async function handleAdmin(env, request, url, path) {
  const key = request.headers.get("X-Admin-Key") || "";
  if (!env.ADMIN_KEY) return err("ADMIN_KEY não configurada no Worker", 500);
  if (key !== env.ADMIN_KEY) return err("Chave de admin inválida", 401);
  const m = request.method;

  if (path.startsWith("/admin/subscribers") || path.startsWith("/admin/pro/")) {
    const proAdm = await handleProAdmin(env, request, path);
    if (proAdm) return proAdm;
  }

  if (path === "/admin/endpoint" && m === "GET") {
    return json(await getServerRouting(env));
  }

  if (path === "/admin/endpoint" && (m === "PUT" || m === "POST")) {
    const b = await readBody(request);
    const redir = cleanEndpointUrl(b.redirect_url);
    const boot = cleanEndpointUrl(b.bootstrap_url);
    if (redir === null) return err("URL de migração inválida. Use https://...", 400);
    if (boot === null) return err("URL de JSON de emergência inválida. Use https://...", 400);
    const next = { redirect_url: redir, bootstrap_url: boot, updated_at: now() };
    await kvSet(env, "server:routing", next);
    return json({ ok: true, ...next });
  }

  if (path === "/admin/tts" && m === "GET") {
    const cfg = await ttsConfig(env);
    const month = new Date().toISOString().slice(0, 7);
    const used = (await kvGet(env, `tts:usage:${month}`))?.value?.chars || 0;
    return json({
      provider: cfg.provider,
      source: cfg.source,
      google_key: maskKey(cfg.googleKey),
      azure_key: maskKey(cfg.azureKey),
      azure_region: cfg.azureRegion,
      month,
      used_chars: used,
      limit_chars: ttsLimit(env, cfg.provider),
    });
  }

  if (path === "/admin/tts" && m === "POST") {
    const b = await readBody(request);
    const cur = (await kvGet(env, "tts:config"))?.value || {};
    const clean = (v) => String(v || "").replace(/\s+/g, "").slice(0, 200);
    const next = { ...cur };
    if (b.clear) { delete next.google_key; delete next.azure_key; }
    if (b.google_key !== undefined) next.google_key = clean(b.google_key);
    if (b.azure_key !== undefined) next.azure_key = clean(b.azure_key);
    if (b.azure_region !== undefined) next.azure_region = clean(b.azure_region).toLowerCase() || "brazilsouth";
    await kvSet(env, "tts:config", next);
    return json({ ok: true });
  }

  if (path === "/admin/tts/test" && m === "POST") {
    const b = await readBody(request);
    const res = await synthesizeSpeech(env, {
      text: String(b.text || "Olá! Esta é a voz natural do Harpia Notícias. Se você está ouvindo isso, deu tudo certo."),
      voice: b.voice === "male" ? "male" : "female",
      lang: "pt",
    }, { noCache: true });
    if (!res.ok) return json({ ok: false, error: res.error }, res.status || 502);
    return new Response(res.bytes, { headers: { "Content-Type": "audio/mpeg", "X-TTS-Provider": res.provider, ...CORS } });
  }


  if (path === "/admin/status" && m === "GET") return json(await adminStatus(env));

  if (path === "/admin/refresh" && m === "POST") {
    await runAll(env);
    return json(await adminStatus(env));
  }

  if (path === "/admin/cache/clear" && m === "POST") {
    await env.DB.batch([
      env.DB.prepare("DELETE FROM articles WHERE pinned=0"),
      env.DB.prepare("DELETE FROM kv WHERE k LIKE 'weather:%'"),
      env.DB.prepare("DELETE FROM kv WHERE k LIKE 'sports:sb:%' OR k LIKE 'sports:match:%'"),
    ]);
    return json(await adminStatus(env));
  }

  if (path === "/admin/sources" && m === "GET") {
    const { results } = await env.DB.prepare("SELECT * FROM sources ORDER BY enabled DESC, name ASC").all();
    return json({ sources: results.map((s) => ({ ...s, enabled: !!s.enabled, ...brandFor(s.name) })), categories: CATEGORIES });
  }

  if (path === "/admin/sources/test" && m === "POST") {
    const b = await readBody(request);
    if (!/^https?:\/\//i.test(b.url || "")) return err("URL inválida");
    try {
      const r = await fetchWithTimeout(b.url);
      if (!r.ok) return json({ ok: false, message: "HTTP " + r.status });
      const items = parseFeed(await r.text());
      return json({ ok: items.length > 0, count: items.length, sample: items.slice(0, 3).map((i) => i.title), message: items.length ? "OK" : "Nenhum item encontrado" });
    } catch (e) {
      return json({ ok: false, message: String(e.message || e) });
    }
  }

  if (path === "/admin/sources" && m === "POST") {
    const b = await readBody(request);
    const name = String(b.name || "").trim().slice(0, 80);
    const surl = String(b.url || "").trim();
    const cat = CATEGORIES.includes(b.category) ? b.category : "Geral";
    if (!name || !/^https?:\/\//i.test(surl)) return err("Nome e URL válidos são obrigatórios");
    try {
      const r = await env.DB.prepare("INSERT INTO sources (name,url,category,enabled,lang,created_at) VALUES (?,?,?,?,?,?) RETURNING id")
        .bind(name, surl, cat, b.enabled === false ? 0 : 1, now())
        .first();
      if (b.enabled !== false) {
        try {
          await runRss(env, r.id);
        } catch (_) {}
      }
      return json({ ok: true, id: r.id });
    } catch (e) {
      return err(/UNIQUE/i.test(String(e)) ? "Essa URL já está cadastrada" : String(e.message || e));
    }
  }

  const sm = path.match(/^\/admin\/sources\/(\d+)$/);
  if (sm) {
    const id = Number(sm[1]);
    if (m === "DELETE") {
      await env.DB.batch([
        env.DB.prepare("DELETE FROM articles WHERE source_id=? AND pinned=0").bind(id),
        env.DB.prepare("DELETE FROM sources WHERE id=?").bind(id),
      ]);
      return json({ ok: true });
    }
    if (m === "PUT") {
      const b = await readBody(request);
      const cur = await env.DB.prepare("SELECT * FROM sources WHERE id=?").bind(id).first();
      if (!cur) return err("Fonte não encontrada", 404);
      const name = b.name != null ? String(b.name).trim().slice(0, 80) : cur.name;
      const surl = b.url != null ? String(b.url).trim() : cur.url;
      const cat = b.category != null && CATEGORIES.includes(b.category) ? b.category : cur.category;
      const enabled = b.enabled != null ? (b.enabled ? 1 : 0) : cur.enabled;
      if (!name || !/^https?:\/\//i.test(surl)) return err("Nome e URL válidos são obrigatórios");
      try {
        await env.DB.prepare("UPDATE sources SET name=?, url=?, category=?, enabled=? WHERE id=?").bind(name, surl, cat, enabled, id).run();
      } catch (e) {
        return err(/UNIQUE/i.test(String(e)) ? "Essa URL já está cadastrada" : String(e.message || e));
      }
      if (cat !== cur.category) await env.DB.prepare("UPDATE articles SET category=? WHERE source_id=?").bind(cat, id).run();
      if (enabled && (!cur.enabled || surl !== cur.url)) {
        try {
          await runRss(env, id);
        } catch (_) {}
      }
      return json({ ok: true });
    }
  }

  if (path === "/admin/articles" && m === "GET") {
    const items = await queryArticles(env, {
      q: (url.searchParams.get("q") || "").trim() || null,
      limit: url.searchParams.get("limit") || 40,
      pinnedOnly: url.searchParams.get("pinned") === "1",
      includeHidden: true,
    });
    return json({ items });
  }

  const am = path.match(/^\/admin\/articles\/(\d+)\/(pin|hide)$/);
  if (am && m === "POST") {
    const b = await readBody(request);
    const id = Number(am[1]);
    if (am[2] === "pin") {
      const on = b.pinned !== false;
      await env.DB.prepare("UPDATE articles SET pinned=?, pinned_at=? WHERE id=?").bind(on ? 1 : 0, on ? now() : 0, id).run();
    } else {
      await env.DB.prepare("UPDATE articles SET hidden=? WHERE id=?").bind(b.hidden === false ? 0 : 1, id).run();
    }
    return json({ ok: true });
  }

  if (path === "/admin/push" && m === "GET") {
    const { results } = await env.DB.prepare("SELECT * FROM pushes ORDER BY id DESC LIMIT 30").all();
    return json({ items: results, topics: PUSH_TOPICS });
  }

  if (path === "/admin/push" && m === "POST") {
    const b = await readBody(request);
    const title = String(b.title || "").trim().slice(0, 120);
    const body = String(b.body || "").trim().slice(0, 500);
    const topic = PUSH_TOPICS.includes(b.topic) ? b.topic : "Geral";
    const link = /^https?:\/\//i.test(b.link || "") ? b.link : "";
    if (!title || !body) return err("Título e mensagem são obrigatórios");
    const r = await env.DB.prepare("INSERT INTO pushes (title,body,topic,link,created_at) VALUES (?,?,?,?,?) RETURNING id")
      .bind(title, body, topic, link, now())
      .first();
    return json({ ok: true, id: r.id });
  }

  if (path === "/admin/release" && m === "GET") {
    const [appS, appB, appA, admS, admB, admA, legApp, legAdm] = await Promise.all([
      kvGet(env, "release:app:stable"), kvGet(env, "release:app:beta"), kvGet(env, "release:app:alpha"),
      kvGet(env, "release:admin:stable"), kvGet(env, "release:admin:beta"), kvGet(env, "release:admin:alpha"),
      kvGet(env, "release:app"), kvGet(env, "release:admin"),
    ]);
    const [histApp, histAdm, forceApp] = await Promise.all([
      kvGet(env, "release:history:app"),
      kvGet(env, "release:history:admin"),
      kvGet(env, "release:force_update:app"),
    ]);
    return json({
      force_update_app: Boolean(forceApp?.value?.enabled),
      app: appS?.value || legApp?.value || null,
      admin: admS?.value || legAdm?.value || null,
      channels: {
        app: { stable: appS?.value || legApp?.value || null, beta: appB?.value || null, alpha: appA?.value || null },
        admin: { stable: admS?.value || legAdm?.value || null, beta: admB?.value || null, alpha: admA?.value || null },
      },
      history: {
        app: Array.isArray(histApp?.value) ? histApp.value : [],
        admin: Array.isArray(histAdm?.value) ? histAdm.value : [],
      },
    }, 200, { "Cache-Control": "no-store" });
  }

  if (path === "/admin/release/force-update" && m === "POST") {
    const b = await readBody(request);
    const enabled = Boolean(b.enabled);
    await kvSet(env, "release:force_update:app", { enabled, updated_at: now() });
    return json({ ok: true, enabled });
  }

  if (path === "/admin/release" && m === "POST") {
    const b = await readBody(request);
    const target = b.target === "admin" ? "admin" : "app";
    const rawCh = String(b.channel || "stable").toLowerCase();
    const channel = rawCh === "alpha" || rawCh === "beta" ? rawCh : "stable";
    const info = {
      target,
      channel,
      version_code: Number(b.version_code || 0),
      version_name: String(b.version_name || "").trim(),
      notes: String(b.notes || "").trim(),
      download_url: String(b.download_url || "").trim(),
      asset_api_url: String(b.asset_api_url || "").trim(),
      updated_at: now(),
    };
    if (!info.version_code || info.version_code <= 0 || !info.download_url) {
      return err("version_code e download_url são obrigatórios", 400);
    }
    const tNow = now();
    await env.DB.prepare("INSERT OR REPLACE INTO kv (k, v, updated_at) VALUES (?, ?, ?)").bind(`release:${target}:${channel}`, JSON.stringify(info), tNow).run();
    if (channel === "stable") {
      await env.DB.prepare("INSERT OR REPLACE INTO kv (k, v, updated_at) VALUES (?, ?, ?)").bind(`release:${target}`, JSON.stringify(info), tNow).run();
    }
    try {
      const hKey = `release:history:${target}`;
      const curHist = Array.isArray((await kvGet(env, hKey))?.value) ? (await kvGet(env, hKey)).value : [];
      const nextHist = [info, ...curHist.filter((r) => Number(r?.version_code) !== info.version_code)].slice(0, 12);
      await env.DB.prepare("INSERT OR REPLACE INTO kv (k, v, updated_at) VALUES (?, ?, ?)").bind(hKey, JSON.stringify(nextHist), tNow).run();
    } catch (_) {}
    return json({ ok: true, release: info }, 200, { "Cache-Control": "no-store" });
  }

  if (path === "/admin/devices" && m === "GET") {
    await ensureProSchema(env);
    await ensurePoolSchema(env);
    const { results } = await env.DB.prepare(
      `SELECT d.device_id, d.label, d.app_version, d.channel, d.last_seen,
              COALESCE(d.name, '') AS name, COALESCE(d.admin_note, '') AS admin_note,
              COALESCE(d.interests, '') AS interests, COALESCE(d.teams, '') AS teams,
              COALESCE(d.feature_clicks, '{}') AS feature_clicks,
              COALESCE(s.email, '') AS email,
              COALESCE(s.plan, 'free') AS plan,
              COALESCE(s.status, '') AS sub_status,
              COALESCE(s.expires_at, 0) AS expires_at,
              COALESCE(s.access_code, '') AS access_code,
              COALESCE((SELECT pm.nickname FROM pool_members pm WHERE pm.device_id = d.device_id ORDER BY pm.joined_at DESC LIMIT 1), '') AS nickname
       FROM devices d
       LEFT JOIN subscribers s ON s.active_device_id = d.device_id
       ORDER BY d.last_seen DESC LIMIT 150`
    ).all();
    return json({ devices: results || [] });
  }

  if (path === "/admin/device/grant-plan" && m === "POST") {
    await ensureProSchema(env);
    const b = await readBody(request);
    const devId = String(b.device_id || "").trim().slice(0, 80);
    if (!devId) return err("device_id obrigatório");
    const planRaw = String(b.plan || "vip").trim().toLowerCase();
    const plan = planRaw === "vip" ? "vip" : (planRaw === "pro" ? "pro" : "free");
    const days = Math.max(0, Math.min(3650, Math.floor(Number(b.days ?? 0))));
    const tNow = now();

    if (plan === "free") {
      await env.DB.prepare(
        "UPDATE subscribers SET status='suspended', token_version=COALESCE(token_version,1)+1, updated_at=? WHERE active_device_id=?"
      ).bind(tNow, devId).run();
      return json({ ok: true, plan: "free", revoked: true });
    }

    const expiresAt = days === 0 ? UNLIMITED_EXPIRES : (tNow + days * 86400e3);
    const existing = await env.DB.prepare(
      "SELECT id, email, access_code, token_version FROM subscribers WHERE active_device_id=? ORDER BY updated_at DESC LIMIT 1"
    ).bind(devId).first();
    const devRow = await env.DB.prepare("SELECT label, name, channel FROM devices WHERE device_id=?").bind(devId).first();
    const devLabel = String(devRow?.label || "").trim();
    const devChannel = String(devRow?.channel || "stable").trim() || "stable";

    if (existing) {
      await env.DB.prepare(
        "UPDATE subscribers SET plan=?, status='active', expires_at=?, device_label=?, updated_at=? WHERE id=?"
      ).bind(plan, expiresAt, devLabel, tNow, existing.id).run();
      return json({ ok: true, plan, expires_at: expiresAt, email: existing.email, access_code: existing.access_code });
    } else {
      const shortId = devId.replace(/[^a-zA-Z0-9]/g, "").slice(0, 8).toLowerCase() || "cliente";
      const email = `remoto-${shortId}@harpia.app`;
      const code = generateAccessCode();
      await env.DB.prepare(
        `INSERT INTO subscribers (email, access_code, plan, status, expires_at, active_device_id, device_label, token_version, channel, email_digest, created_at, updated_at)
         VALUES (?, ?, ?, 'active', ?, ?, ?, 1, ?, 0, ?, ?)`
      ).bind(email, code, plan, expiresAt, devId, devLabel, devChannel, tNow, tNow).run();
      return json({ ok: true, plan, expires_at: expiresAt, email, access_code: code });
    }
  }

  if (path === "/admin/ranking" && m === "GET") {
    await ensureProSchema(env);
    const { results } = await env.DB.prepare(
      `SELECT d.last_seen, COALESCE(d.interests, '') AS interests, COALESCE(d.teams, '') AS teams,
              COALESCE(d.feature_clicks, '{}') AS feature_clicks,
              COALESCE(s.status, '') AS sub_status, COALESCE(s.expires_at, 0) AS expires_at
       FROM devices d
       LEFT JOIN subscribers s ON s.active_device_id = d.device_id
       ORDER BY d.last_seen DESC LIMIT 300`
    ).all();
    const rows = results || [];
    const tNow = now();
    let onlineToday = 0;
    let active7d = 0;
    let vipPro = 0;
    const themeMap = new Map();
    const teamMap = new Map();
    const featClicks = new Map();
    const featUsers = new Map();
    let themeBase = 0;
    for (const r of rows) {
      const ls = Number(r.last_seen || 0);
      if (ls > 0 && tNow - ls <= 86400e3) onlineToday++;
      if (ls > 0 && tNow - ls <= 7 * 86400e3) active7d++;
      if (r.sub_status === "active" && Number(r.expires_at || 0) > tNow) vipPro++;
      const ints = String(r.interests || "").split(",").map((x) => x.trim()).filter(Boolean);
      if (ints.length) {
        themeBase++;
        for (const it of new Set(ints)) themeMap.set(it, (themeMap.get(it) || 0) + 1);
      }
      const tms = String(r.teams || "").split(",").map((x) => x.trim()).filter(Boolean);
      for (const tm of new Set(tms)) teamMap.set(tm, (teamMap.get(tm) || 0) + 1);
      try {
        const fc = JSON.parse(r.feature_clicks || "{}");
        if (fc && typeof fc === "object") {
          for (const [k, v] of Object.entries(fc)) {
            const n = Number(v || 0);
            if (n > 0) {
              featClicks.set(k, (featClicks.get(k) || 0) + n);
              featUsers.set(k, (featUsers.get(k) || 0) + 1);
            }
          }
        }
      } catch (_) {}
    }
    const denom = Math.max(1, themeBase);
    const themes = [...themeMap.entries()]
      .sort((a, b) => b[1] - a[1])
      .slice(0, 12)
      .map(([name, count]) => ({ name, count, pct: Math.round((count / denom) * 100) }));
    const features = [...featClicks.entries()]
      .sort((a, b) => b[1] - a[1])
      .slice(0, 12)
      .map(([name, clicks]) => ({ name, clicks, users: featUsers.get(name) || 1 }));
    const teams = [...teamMap.entries()]
      .sort((a, b) => b[1] - a[1])
      .slice(0, 10)
      .map(([name, count]) => ({ name, count }));
    return json({
      total_devices: rows.length,
      online_today: onlineToday,
      active_7d: active7d,
      vip_pro: vipPro,
      themes,
      features,
      teams,
    });
  }

  if (path === "/admin/devices" && m === "POST") {
    await ensureProSchema(env);
    const b = await readBody(request);
    const devId = String(b.device_id || "").trim();
    if (!devId) return err("device_id obrigatório");
    if (b.note !== undefined) {
      const note = String(b.note || "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, 40);
      await env.DB.prepare("UPDATE devices SET admin_note=? WHERE device_id=?").bind(note, devId).run();
      if (b.channel === undefined) return json({ ok: true, device_id: devId, admin_note: note });
    }
    const ch = b.channel === "alpha" || b.channel === "beta" ? b.channel : "stable";
    await env.DB.prepare("UPDATE devices SET channel=? WHERE device_id=?").bind(ch, devId).run();
    await env.DB.prepare("UPDATE subscribers SET channel=?, updated_at=? WHERE active_device_id=?").bind(ch, now(), devId).run();
    return json({ ok: true, device_id: devId, channel: ch });
  }

  if (path === "/admin/release/serve" && m === "POST") {
    const b = await readBody(request);
    const target = b.target === "admin" ? "admin" : "app";
    const toCh = b.channel === "alpha" || b.channel === "beta" ? b.channel : "stable";
    const vc = Number(b.version_code || 0);
    const hKey = `release:history:${target}`;
    const [hEntry, aEntry, bEntry, sEntry] = await Promise.all([
      kvGet(env, hKey),
      kvGet(env, `release:${target}:alpha`),
      kvGet(env, `release:${target}:beta`),
      kvGet(env, `release:${target}:stable`),
    ]);
    const pool = [
      ...(Array.isArray(hEntry?.value) ? hEntry.value : []),
      aEntry?.value, bEntry?.value, sEntry?.value,
    ].filter(Boolean);
    const found = pool.find((r) => Number(r?.version_code) === vc);
    if (!found) return err(`Versão ${vc} não encontrada no histórico de ${target}`, 404);
    const tNow = now();
    const updated = { ...found, channel: toCh, updated_at: tNow };
    await env.DB.prepare("INSERT OR REPLACE INTO kv (k, v, updated_at) VALUES (?, ?, ?)").bind(`release:${target}:${toCh}`, JSON.stringify(updated), tNow).run();
    if (toCh === "stable") {
      await env.DB.prepare("INSERT OR REPLACE INTO kv (k, v, updated_at) VALUES (?, ?, ?)").bind(`release:${target}`, JSON.stringify(updated), tNow).run();
    }
    return json({ ok: true, release: updated }, 200, { "Cache-Control": "no-store" });
  }

  if (path === "/admin/release/promote" && m === "POST") {
    const b = await readBody(request);
    const target = b.target === "admin" ? "admin" : "app";
    const fromCh = b.from === "beta" ? "beta" : "alpha";
    const toCh = b.to === "beta" ? "beta" : "stable";
    const src = (await kvGet(env, `release:${target}:${fromCh}`))?.value;
    if (!src) return err(`Nenhuma versão encontrada no canal ${fromCh} para ${target}`);
    let nextVerName = String(src.version_name || "");
    if (toCh === "stable") {
      const curStable = (await kvGet(env, `release:${target}:stable`))?.value;
      const sameBuild = curStable && Number(curStable.version_code) === Number(src.version_code);
      if (sameBuild && curStable.version_name) {
        nextVerName = String(curStable.version_name);
      } else {
        const stableMajor = parseInt(String(curStable?.version_name || "0").split(".")[0], 10) || 0;
        const srcMajor = parseInt(String(src.version_name || "0").split(".")[0], 10) || 0;
        const nextInt = Math.max(stableMajor, srcMajor) + 1;
        nextVerName = `${nextInt}.0`;
      }
    }
    const promoted = {
      ...src,
      channel: toCh,
      version_name: nextVerName,
      raw_version_name: src.raw_version_name || src.version_name,
      updated_at: now(),
    };
    await kvSet(env, `release:${target}:${toCh}`, promoted);
    if (toCh === "stable") await kvSet(env, `release:${target}`, promoted);
    return json({ ok: true, release: promoted });
  }

  return err("Rota não encontrada", 404);
}

// ---------------------------------------------------------------- v0.42 Harpia Copiloto Proativo (Exclusivo VIP)

async function handleCopilotAsk(env, request) {
  await ensureProSchema(env);
  const cfg = await getProConfig(env);
  const token = request.headers.get("X-Pro-Token") || "";
  const check = token ? await verifyProToken(env, token) : { valid: false, subscriber: null };

  const b = await readBody(request);
  const prompt = String(b.prompt || "").trim().slice(0, 280);
  if (!prompt) return err("Digite uma pergunta para o Copiloto.", 400);

  const rawPlan = (check.valid && check.subscriber) ? String(check.subscriber.plan || "pro").toLowerCase() : "free";
  const planTier = rawPlan === "vip" ? "vip" : (rawPlan === "pro" ? "pro" : "free");
  const dailyLimit = planTier === "vip"
    ? Number(cfg.vip_copilot_daily ?? 50)
    : (planTier === "pro" ? Number(cfg.pro_copilot_daily ?? 15) : Number(cfg.free_copilot_daily ?? 3));

  const devId = String(b.device_id || "").trim().slice(0, 80);
  const ipFallback = (request.headers.get("CF-Connecting-IP") || "anon").slice(0, 40);
  const actorId = (check.valid && check.subscriber) ? `sub_${check.subscriber.id}` : `dev_${devId || ipFallback}`;

  const windowDays = [7, 15, 30, 90].includes(Number(b.window_days)) ? Number(b.window_days) : 30;
  const userName = String(b.user_name || "").trim().slice(0, 40);
  const teams = Array.isArray(b.teams) ? b.teams.map((t) => String(t || "").trim()).filter(Boolean).slice(0, 5) : [];
  const hasLat = b.lat != null && String(b.lat).trim() !== "" && Number.isFinite(Number(b.lat));
  const hasLon = b.lon != null && String(b.lon).trim() !== "" && Number.isFinite(Number(b.lon));
  const lat = hasLat ? Number(b.lat) : null;
  const lon = hasLon ? Number(b.lon) : null;

  // Limite diário dinâmico por plano (Gratuito / Pro / VIP) controlado pelo Admin
  const dayKey = new Date(now() - 3 * 3600e3).toISOString().slice(0, 10);
  const rlKey = `copilot:rl:${actorId}:${dayKey}`;
  const rlRec = (await kvGet(env, rlKey))?.value || { count: 0 };
  const usedBefore = Number(rlRec.count || 0);
  if (dailyLimit <= 0 || usedBefore >= dailyLimit) {
    const upgradeHint = planTier === "free"
      ? `Você usou suas ${dailyLimit} perguntas grátis de hoje no Copiloto. Assine Pro (${cfg.pro_copilot_daily ?? 15}/dia) ou VIP (${cfg.vip_copilot_daily ?? 50}/dia) para continuar agora!`
      : (planTier === "pro"
        ? `Você atingiu as ${dailyLimit} perguntas de hoje do plano Pro. Faça upgrade para o VIP (${cfg.vip_copilot_daily ?? 50}/dia) ou volte amanhã!`
        : `Você atingiu o limite diário de ${dailyLimit} perguntas ao Copiloto. Volte amanhã!`);
    return json({ ok: false, error: upgradeHint, quota_exceeded: true, plan_tier: planTier, daily_limit: dailyLimit, used_today: usedBefore, remaining_today: 0 }, 429);
  }

  // Detecta moeda/cripto citada na pergunta para puxar histórico real da janela (7d/15d/30d/90d)
  const pLower = prompt.toLowerCase();
  const assetPatterns = [
    ["BTC", /\b(bitcoin|btc|cripto|criptomoeda)/i],
    ["ETH", /\b(ethereum|eth)\b/i],
    ["SOL", /\b(solana|sol)\b/i],
    ["USD", /\b(d[oó]lar|usd)\b/i],
    ["EUR", /\b(euro|eur)\b/i],
    ["GBP", /\b(libra|gbp)\b/i],
    ["JPY", /\b(iene|jpy)\b/i],
    ["ARS", /\b(peso\s*argentino|ars)\b/i],
  ];
  const mentionedSym = assetPatterns.find(([, re]) => re.test(pLower))?.[0] || null;
  const apiRange = windowDays === 7 ? "7d" : windowDays === 90 ? "90d" : "30d";

  // Extrai palavras-chave da pergunta para buscar notícias específicas no banco D1
  const stopWords = new Set(["como", "qual", "quais", "para", "sobre", "hoje", "ontem", "amanha", "amanhã", "esta", "está", "estao", "estão", "isso", "esse", "essa", "voce", "você", "pode", "quero", "saber", "projecao", "projeção", "projecoes", "projeções", "previsao", "previsão", "tendencia", "tendência", "vale", "pena", "agora", "ultimos", "últimos", "dias", "mes", "mês", "ano", "porque", "por", "que", "com", "sem", "dos", "das", "uma", "uns", "umas", "vai", "ter", "fazer", "fala", "fale", "diga", "me", "meu", "minha"]);
  const kws = prompt
    .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, " ")
    .split(/\s+/)
    .filter((w) => w.length >= 3 && !stopWords.has(w))
    .slice(0, 3);
  if (mentionedSym === "BTC" && !kws.includes("bitcoin")) kws.unshift("bitcoin");

  const searchTopicNews = async () => {
    if (!kws.length) return [];
    const clauses = kws.map(() => "(LOWER(title) LIKE ? OR LOWER(summary) LIKE ?)").join(" OR ");
    const binds = [];
    for (const kw of kws) {
      const pat = `%${kw}%`;
      binds.push(pat, pat);
    }
    const r = await env.DB.prepare(
      `SELECT title, summary, category FROM articles WHERE hidden=0 AND (${clauses}) ORDER BY published DESC LIMIT 5`
    ).bind(...binds).all();
    return r.results || [];
  };

  // Coleta contexto real e fresco do próprio Harpia Notícias (cotações, histórico do ativo, notícias do tema e clima)
  const [fin, topNews, topicNews, assetHist, weather] = await Promise.all([
    financeData(env).catch(() => null),
    env.DB.prepare(
      `SELECT title, category FROM articles WHERE hidden=0 ORDER BY pinned DESC, published DESC LIMIT 6`
    ).all().then((r) => r.results || []).catch(() => []),
    searchTopicNews().catch(() => []),
    mentionedSym ? getCurrencyHistory(env, mentionedSym, apiRange).catch(() => null) : Promise.resolve(null),
    lat != null && lon != null ? getWeather(env, lat, lon).catch(() => null) : Promise.resolve(null),
  ]);

  const quotesSummary = (fin?.quotes || [])
    .slice(0, 8)
    .map((q) => `${q.symbol} (${q.name}): ${q.display} (${Number(q.change || 0) >= 0 ? "+" : ""}${Number(q.change || 0).toFixed(2)}%)`)
    .join(" | ");
  const moversSummary = (fin?.movers || [])
    .slice(0, 6)
    .map((m) => `${m.symbol}: R$ ${Number(m.value || 0).toFixed(2)} (${Number(m.change || 0) >= 0 ? "+" : ""}${Number(m.change || 0).toFixed(2)}%)`)
    .join(" | ");

  let assetDetail = "";
  if (assetHist && Number(assetHist.value) > 0) {
    let winMin = Number(assetHist.min || 0);
    let winMax = Number(assetHist.max || 0);
    if (windowDays === 15 && Array.isArray(assetHist.points) && assetHist.points.length >= 4) {
      const half = assetHist.points.slice(-Math.max(2, Math.floor(assetHist.points.length / 2)));
      winMin = Math.min(...half);
      winMax = Math.max(...half);
    }
    const distMin = winMin > 0 ? (((assetHist.value - winMin) / winMin) * 100).toFixed(1) : "0";
    const distMax = winMax > 0 ? (((winMax - assetHist.value) / winMax) * 100).toFixed(1) : "0";
    assetDetail = `${assetHist.name} (${assetHist.symbol}) agora: ${assetHist.display} (${Number(assetHist.change || 0) >= 0 ? "+" : ""}${Number(assetHist.change || 0).toFixed(2)}% hoje) | Janela de ${windowDays} dias: mínima ${fmtBRL(winMin, assetHist.symbol === "BTC" ? 0 : 2)}, máxima ${fmtBRL(winMax, assetHist.symbol === "BTC" ? 0 : 2)} (está ${distMin}% acima da mínima e ${distMax}% abaixo da máxima).`;
  }

  const topicNewsSummary = topicNews
    .map((a) => `[${a.category}] ${a.title}${a.summary ? ` — ${stripHtml(a.summary).slice(0, 140)}` : ""}`)
    .join("\n");
  const headlinesSummary = topNews.map((a) => `[${a.category}] ${a.title}`).join("\n");
  const wDesc = weather?.description ? `, ${weather.description}` : "";
  const maxRain6h = weather ? Math.max(0, ...(weather.hourly || []).slice(0, 6).map((h) => Number(h.rain || 0))) : 0;
  const weatherSummary = weather
    ? `${weather.city || "Cidade"}: ${weather.temp}°C${wDesc}, chuva próx. 6h até ${maxRain6h}%${weather.alert ? ` (Alerta: ${weather.alert.title})` : ""}`
    : "Não informado";

  // Montador inteligente determinístico de contingência (garante resposta útil com dados reais mesmo se a IA estiver offline)
  const buildSmartFallback = () => {
    const pLow = prompt.toLowerCase();
    const greet = userName ? `Oi, ${userName}! ` : "";
    const usd = (fin?.quotes || []).find((q) => String(q.symbol || "").toUpperCase() === "USD");
    const ibov = (fin?.quotes || []).find((q) => String(q.symbol || "").toUpperCase() === "IBOV");
    if (/chov|chuva|tempo|clima|calor|frio|guarda-chuva/.test(pLow)) {
      if (weather) {
        const maxRain = Math.max(0, ...(weather.hourly || []).slice(0, 6).map((h) => Number(h.rain || 0)));
        const rainMsg = maxRain >= 50
          ? `A chance de chuva chega a ${maxRain}% nas próximas horas — vale levar guarda-chuva.`
          : maxRain > 15
            ? `Há possibilidade leve de chuva (${maxRain}%) nas próximas horas.`
            : "Sem previsão de chuva forte nas próximas horas.";
        return `${greet}Em ${weather.city || "sua cidade"}, agora faz ${weather.temp}°C${wDesc}. ${rainMsg}`;
      }
      return `${greet}Ative a localização ou escolha sua cidade no topo da tela Início para eu checar a chuva exata da sua região.`;
    }
    if (/d[oó]lar|usd|euro|bolsa|ibov|mercado|a[cç][aã]o|bitcoin|btc|moeda/.test(pLow)) {
      const parts = [];
      if (usd) parts.push(`O dólar está em ${usd.display} (${Number(usd.change || 0) >= 0 ? "+" : ""}${Number(usd.change || 0).toFixed(2)}% hoje)`);
      if (ibov) parts.push(`o Ibovespa marca ${ibov.display} (${Number(ibov.change || 0) >= 0 ? "+" : ""}${Number(ibov.change || 0).toFixed(2)}%)`);
      const ecoNews = topNews.find((a) => /econom|mercad|d[oó]lar|juros|bc|bolsa|infla/i.test(`${a.category} ${a.title}`));
      const newsPart = ecoNews ? ` Destaque de mercado agora: "${ecoNews.title}".` : "";
      if (parts.length) return `${greet}${parts.join(" e ")}.${newsPart} Você pode comparar na janela de ${windowDays} dias na aba Finanças.`;
      return `${greet}Confira as cotações atualizadas e a janela de ${windowDays} dias na aba Finanças.${newsPart}`;
    }
    const bullets = [];
    if (topNews.length) bullets.push(`Manchete: ${topNews[0].title}`);
    if (topNews.length > 1) bullets.push(`Também em destaque: ${topNews[1].title}`);
    if (usd) bullets.push(`Dólar a ${usd.display} (${Number(usd.change || 0) >= 0 ? "+" : ""}${Number(usd.change || 0).toFixed(2)}%)`);
    if (weather) bullets.push(`${weather.city || "Clima"}: ${weather.temp}°C${wDesc}`);
    return `${greet}${bullets.join(". ")}.`;
  };

  if (!env.AI) {
    return json({ ok: true, answer: buildSmartFallback(), mode: "live_data" });
  }

  const sysPrompt = [
    "Você é o Harpia Copiloto, assistente pessoal VIP do app Harpia Notícias.",
    "Responda SEMPRE em português do Brasil, em tom humano, claro, objetivo e útil (3 a 5 frases).",
    "NUNCA diga frases robóticas como 'no contexto fornecido', 'não tenho informações' ou 'verifique outras fontes'.",
    "Para números, cotações, mínimas/máximas, clima e notícias de hoje, use os dados reais do painel abaixo sem inventar valores.",
    "Quando o usuário perguntar sobre projeção, tendência, futuro ou análise de um ativo (como Bitcoin, Dólar ou ações): 1) comece citando o preço atual e onde ele está na mínima/máxima da janela configurada; 2) conecte com as notícias recentes do tema se houver; 3) explique de forma educativa os principais fatores que costumam movimentar esse ativo (ex: juros dos EUA, fluxo institucional, volatilidade, cenário macro) e lembre naturalmente que não há garantia de retorno nem recomendação direta de compra/venda.",
    `Janela histórica preferida pelo usuário: últimos ${windowDays} dias.`,
    userName ? `Nome do usuário: ${userName}.` : "",
    teams.length ? `Times favoritos: ${teams.join(", ")}.` : "",
  ].filter(Boolean).join(" ");

  const macroNow = await getMacroIndicators(env).catch(() => null);
  const macroSummary = macroNow
    ? `Momento atual Brasil: Selic ${macroNow.selic}, CDI ${macroNow.cdi}, IPCA 12m ${macroNow.ipca}, Humor Cripto ${macroNow.fear_greed_value}/100 (${macroNow.fear_greed_label}). Projeções Boletim Focus (Banco Central) — ${macroNow.focus_year}: Selic ${macroNow.focus_selic}, IPCA ${macroNow.focus_ipca}, Dólar ${macroNow.focus_usd}, PIB ${macroNow.focus_pib} | ${macroNow.focus_next_year}: Selic ${macroNow.focus_selic_next}, IPCA ${macroNow.focus_ipca_next}, Dólar ${macroNow.focus_usd_next}, PIB ${macroNow.focus_pib_next}. ${macroNow.outlook_summary}`
    : "";

  const ctxBlock = [
    assetDetail ? `Ativo consultado em detalhe:\n${assetDetail}` : "",
    macroSummary ? `Economia & Projeções (Focus BC):\n${macroSummary}` : "",
    `Cotações atuais: ${quotesSummary || "indisponíveis"}`,
    moversSummary ? `Ações B3: ${moversSummary}` : "",
    `Clima: ${weatherSummary}`,
    topicNewsSummary ? `Notícias recentes relacionadas à pergunta:\n${topicNewsSummary}` : "",
    `Principais manchetes gerais agora:\n${headlinesSummary || "nenhuma"}`,
  ].filter(Boolean).join("\n\n");

  const models = [
    "@cf/meta/llama-3.1-8b-instruct-fast",
    "@cf/meta/llama-3.2-3b-instruct",
    "@cf/meta/llama-3.1-8b-instruct",
  ];
  for (const model of models) {
    try {
      const run = env.AI.run(model, {
        messages: [
          { role: "system", content: sysPrompt },
          { role: "user", content: `Contexto em tempo real:\n${ctxBlock}\n\nPergunta do usuário: ${prompt}` },
        ],
        max_tokens: 320,
        temperature: 0.25,
      });
      const out = await Promise.race([run, new Promise((_, rej) => setTimeout(() => rej(new Error("timeout")), 11000))]);
      const answer = String(out?.response || out?.result?.response || "").trim();
      if (answer) {
        const usedAfter = usedBefore + 1;
        await kvSet(env, rlKey, { count: usedAfter }).catch(() => {});
        return json({ ok: true, answer, mode: "ai", plan_tier: planTier, daily_limit: dailyLimit, used_today: usedAfter, remaining_today: Math.max(0, dailyLimit - usedAfter) });
      }
    } catch (_) {
      // tenta próximo modelo da cadeia
    }
  }
  const usedAfter = usedBefore + 1;
  await kvSet(env, rlKey, { count: usedAfter }).catch(() => {});
  return json({ ok: true, answer: buildSmartFallback(), mode: "live_data", plan_tier: planTier, daily_limit: dailyLimit, used_today: usedAfter, remaining_today: Math.max(0, dailyLimit - usedAfter) });
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    try {
      await ensureSchema(env);
      if (path === "/api/webhook/mercadopago" && request.method === "POST") {
        return await handleMercadoPagoWebhook(env, request, url);
      }
      if (path === "/baixar" && request.method === "GET") {
        // v0.18 — link curto que vai no resumo enviado pelo WhatsApp
        return new Response(downloadPage(`${url.origin}/api/download/app?channel=stable`), {
          headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "public, max-age=300" },
        });
      }
      const vipInv = path.match(/^\/convite\/(HRPA-[A-Za-z0-9]{4}-[A-Za-z0-9]{4}-[A-Za-z0-9]{4})$/);
      if (vipInv && request.method === "GET") {
        await ensureProSchema(env);
        const code = vipInv[1].toUpperCase();
        const sub = await env.DB.prepare("SELECT plan, status, expires_at, channel FROM subscribers WHERE UPPER(access_code)=?").bind(code).first();
        const valid = sub && sub.status === "active" && Number(sub.expires_at) > now();
        const exp = Number(sub?.expires_at || 0);
        const validity = exp >= UNLIMITED_EXPIRES - 86400e3 ? "Acesso sem data para acabar." : `Válido até ${new Date(exp - 3 * 3600e3).toISOString().slice(0, 10).split("-").reverse().join("/")}.`;
        const html = valid
          ? invitePage({
              title: sub.plan === "vip" ? "Você ganhou acesso VIP ao Harpia Notícias" : "Seu acesso ao Harpia Pro está pronto",
              badge: sub.plan === "vip" ? "CONVITE VIP ★" : "HARPIA PRO ★",
              lines: [
                "Notícias, placar ao vivo com alerta de gol, tabelas, o seu time, bolão com os amigos e o resumo diário em áudio — tudo liberado.",
                validity,
              ],
              code,
              deepLink: `harpianoticias://vip?code=${code}`,
              downloadUrl: `${url.origin}/api/download/app?channel=${sub.channel === "alpha" || sub.channel === "beta" ? sub.channel : "stable"}`,
            })
          : invitePage({ title: "Convite indisponível", badge: "HARPIA NOTÍCIAS", lines: ["Este convite expirou ou foi desativado. Fale com quem te enviou."], ok: false });
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
      }
      const poolInv = path.match(/^\/bolao\/([A-Za-z0-9]{4,10})$/);
      if (poolInv && request.method === "GET") {
        await ensurePoolSchema(env);
        const pool = await poolByCode(env, poolInv[1]);
        const count = pool ? (await env.DB.prepare("SELECT COUNT(*) AS n FROM pool_members WHERE pool_id=?").bind(pool.id).first())?.n || 0 : 0;
        const html = pool
          ? invitePage({
              title: `Entre no bolão “${pool.name}”`,
              badge: "BOLÃO ENTRE AMIGOS ⚽",
              lines: [`${count} ${count === 1 ? "pessoa já está" : "pessoas já estão"} palpitando. Placar exato vale 10 pontos, acertar o vencedor vale 5. Só pontos, sem dinheiro.`],
              code: pool.code,
              deepLink: `harpianoticias://bolao?code=${pool.code}`,
              downloadUrl: `${url.origin}/api/download/app?channel=stable`,
            })
          : invitePage({ title: "Bolão não encontrado", badge: "HARPIA NOTÍCIAS", lines: ["Confira o código com quem te convidou."], ok: false });
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
      }
      if (path === "/assinar") {
        const checkout = env.MP_CHECKOUT_URL || "";
        const btnHtml = checkout
          ? `<a class="btn" href="${checkout}">Assinar Harpia Pro (Pix ou Cartão)</a>`
          : `<p class="muted">Checkout em configuração. Em breve disponível.</p>`;
        const html = `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Assinar Harpia Pro</title><style>body{font-family:system-ui,sans-serif;background:#111318;color:#e3e5ea;margin:0;padding:24px;display:flex;justify-content:center}.card{max-width:460px;width:100%;background:#1e2128;border-radius:24px;padding:28px;border:1px solid #30343c}h1{margin:0 0 8px;font-size:26px}.tag{display:inline-block;background:#a8c7fa;color:#0b2342;font-weight:700;padding:4px 12px;border-radius:99px;font-size:12px;margin-bottom:12px}ul{padding-left:20px;line-height:1.7;color:#c7cdd6}.btn{display:block;text-align:center;background:#a8c7fa;color:#0b2342;text-decoration:none;font-weight:700;padding:15px 18px;border-radius:14px;margin-top:20px}.muted{color:#aeb5c0;font-size:13px;margin-top:14px}</style></head><body><div class="card"><span class="tag">HARPIA PRO ★</span><h1>Notícias limpas, alertas e resumo diário</h1><ul><li>Acompanhe até 5 jogos ao vivo com alerta de gol</li><li>Harpia em 5 minutos completo, com todas as manchetes e seus times</li><li>Bolões ilimitados com os amigos</li><li>Resumo automático do mercado e boletins exclusivos</li><li>Envio do resumo diário direto no seu e-mail</li><li>Alertas ilimitados de compra e venda (Dólar, Euro, B3)</li><li>Múltiplos times em Esportes e leitura offline ilimitada</li></ul>${btnHtml}<p class="muted">Após o pagamento, seu código de acesso (HRPA-XXXX-XXXX-XXXX) chega automaticamente no e-mail informado.</p></div></body></html>`;
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8" } });
      }
      if (path === "/api/copilot/ask" && request.method === "POST") {
        return await handleCopilotAsk(env, request);
      }
      if (path === "/api/tts" && request.method === "POST") {
        const b = await readBody(request);
        const res = await synthesizeSpeech(env, b);
        if (!res.ok) return json({ ok: false, fallback: true, error: res.error }, res.status || 502);
        return new Response(res.bytes, {
          headers: { "Content-Type": "audio/mpeg", "Cache-Control": "public, max-age=86400", "X-TTS-Provider": res.provider, "X-TTS-Cache": res.cached ? "hit" : "miss", ...CORS },
        });
      }
      if (path === "/api/tts/status") {
        const cfg = await ttsConfig(env);
        const month = new Date().toISOString().slice(0, 7);
        const used = (await kvGet(env, `tts:usage:${month}`))?.value?.chars || 0;
        return json({ provider: cfg.provider, month, used_chars: used, limit_chars: ttsLimit(env, cfg.provider) });
      }
      if (path === "/privacy") {
        const html = `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Política de Privacidade · Harpia Notícias</title><style>body{font-family:system-ui,sans-serif;max-width:720px;margin:32px auto;padding:0 20px;line-height:1.6;color:#1b1e24;background:#f7f8fa}h1{font-size:24px}h2{font-size:18px;margin-top:24px}</style></head><body><h1>Política de Privacidade — Harpia Notícias</h1><p>Atualizada em dezembro de 2026.</p><h2>1. Dados coletados</h2><p><strong>Identificador interno do app e preferências:</strong> geramos um identificador aleatório (UUID, sem acesso a IMEI ou serial do aparelho), modelo do dispositivo, versão instalada, temas/times escolhidos e contadores agregados de uso para entregar atualizações, personalização e melhorias no aplicativo.</p><p><strong>Localização aproximada:</strong> usada opcionalmente apenas para consultar a previsão do tempo da sua cidade. Você pode escolher uma cidade manualmente sem conceder GPS.</p><p><strong>E-mail (Harpia Pro / VIP):</strong> usado exclusivamente para ativar, restaurar em troca de aparelho e enviar resumos por e-mail quando habilitado.</p><h2>2. Armazenamento local e exclusão</h2><p>Sua foto de perfil, preferências de leitura, matérias salvas, times e alertas ficam armazenados localmente no seu aparelho (a foto de perfil nunca é enviada para o servidor). Você pode excluir seus dados de conta diretamente em Perfil &gt; Privacidade e sistema &gt; Excluir dados da conta dentro do aplicativo.</p><h2>3. Conteúdo de terceiros</h2><p>Notícias exibidas são agregadas via feeds públicos com crédito e link para o portal de origem.</p></body></html>`;
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8" } });
      }
      if (path.startsWith("/admin")) return await handleAdmin(env, request, url, path);
      if (path.startsWith("/api/pools")) {
        const poolRes = await handlePools(env, request, url, path);
        if (poolRes) return poolRes;
      }
      if (path === "/api/device/ping" && request.method === "POST") {
        await ensureProSchema(env);
        const b = await readBody(request);
        const devId = String(b.device_id || "").trim().slice(0, 80);
        if (!devId) return err("device_id obrigatório");
        const devLabel = String(b.label || "").trim().slice(0, 60);
        const devVer = String(b.v || "").trim().slice(0, 20);
        const devName = String(b.name || "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, 40);
        const ints = Array.isArray(b.interests)
          ? b.interests.map((x) => String(x || "").trim()).filter(Boolean).slice(0, 15).join(",")
          : String(b.interests || "").trim().slice(0, 240);
        const tms = Array.isArray(b.teams)
          ? b.teams.map((x) => String(x || "").trim()).filter(Boolean).slice(0, 8).join(",")
          : String(b.teams || "").trim().slice(0, 160);
        // Mescla cliques acumulados localmente (1 única escrita por sessão no D1!)
        let mergedClicksJson = "";
        if (b.clicks && typeof b.clicks === "object" && Object.keys(b.clicks).length > 0) {
          const prevRow = await env.DB.prepare("SELECT feature_clicks FROM devices WHERE device_id=?").bind(devId).first();
          let cur = {};
          try { cur = JSON.parse(prevRow?.feature_clicks || "{}") || {}; } catch (_) { cur = {}; }
          for (const [k, v] of Object.entries(b.clicks)) {
            const cleanK = String(k || "").trim().slice(0, 40);
            const delta = Math.max(0, Math.min(500, Math.floor(Number(v || 0))));
            if (cleanK && delta > 0) cur[cleanK] = (Number(cur[cleanK] || 0) + delta);
          }
          mergedClicksJson = JSON.stringify(cur).slice(0, 2000);
        }
        await env.DB.prepare(
          `INSERT INTO devices (device_id, label, app_version, channel, last_seen, name, interests, teams, feature_clicks)
           VALUES (?, ?, ?, 'stable', ?, ?, ?, ?, ?)
           ON CONFLICT(device_id) DO UPDATE SET
             label = CASE WHEN excluded.label != '' THEN excluded.label ELSE devices.label END,
             app_version = CASE WHEN excluded.app_version != '' THEN excluded.app_version ELSE devices.app_version END,
             name = CASE WHEN excluded.name != '' THEN excluded.name ELSE devices.name END,
             interests = CASE WHEN excluded.interests != '' THEN excluded.interests ELSE devices.interests END,
             teams = CASE WHEN excluded.teams != '' THEN excluded.teams ELSE devices.teams END,
             feature_clicks = CASE WHEN excluded.feature_clicks != '' THEN excluded.feature_clicks ELSE devices.feature_clicks END,
             last_seen = excluded.last_seen`
        ).bind(devId, devLabel, devVer, now(), devName, ints, tms, mergedClicksJson || "{}").run();
        let remotePlan = null;
        try {
          const sub = await env.DB.prepare(
            "SELECT id, email, plan, status, expires_at, token_version FROM subscribers WHERE active_device_id=? ORDER BY updated_at DESC LIMIT 1"
          ).bind(devId).first();
          if (sub) {
            if (sub.status === "active" && Number(sub.expires_at || 0) > now()) {
              const signed = await signProToken(env, sub.id, devId, Number(sub.token_version || 1));
              remotePlan = {
                active: true,
                token: signed,
                plan: String(sub.plan || "pro").toLowerCase(),
                email: String(sub.email || ""),
                expires_at: Number(sub.expires_at || 0),
              };
            } else if (sub.status === "suspended") {
              remotePlan = { active: false, revoked: true };
            }
          }
        } catch (_) {}
        return json({ ok: true, remote_plan: remotePlan });
      }
      if (path.startsWith("/api/pro/")) {
        const proRes = await handleProPublic(env, request, url, path);
        if (proRes) return proRes;
      }
      if (request.method === "GET") {
        // primeira execução: popula em segundo plano
        const res = await handlePublic(env, url, path);
        if (res) {
          if (path === "/api/home") {
            const lf = await env.DB.prepare("SELECT MAX(last_fetch) AS t FROM sources WHERE enabled=1").first().catch(() => null);
            if (!lf?.t || now() - Number(lf.t) > 90 * 60e3) ctx.waitUntil(runAll(env));
          }
          return res;
        }
      }
      return err("Rota não encontrada", 404);
    } catch (e) {
      return err("Erro interno: " + String(e.message || e), 500);
    }
  },

  async scheduled(event, env, ctx) {
    await ensureSchema(env);
    ctx.waitUntil(runAll(env));
  },
};
