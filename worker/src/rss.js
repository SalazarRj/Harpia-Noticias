// Parser RSS/Atom leve (sem DOM) para Cloudflare Workers.

const ENTITIES = {
  amp: "&", lt: "<", gt: ">", quot: '"', apos: "'", nbsp: " ",
  aacute: "á", agrave: "à", acirc: "â", atilde: "ã", eacute: "é", ecirc: "ê",
  iacute: "í", oacute: "ó", ocirc: "ô", otilde: "õ", uacute: "ú", ccedil: "ç",
  Aacute: "Á", Agrave: "À", Acirc: "Â", Atilde: "Ã", Eacute: "É", Ecirc: "Ê",
  Iacute: "Í", Oacute: "Ó", Ocirc: "Ô", Otilde: "Õ", Uacute: "Ú", Ccedil: "Ç",
  ndash: "–", mdash: "—", hellip: "…", lsquo: "‘", rsquo: "’", ldquo: "“", rdquo: "”",
  ordm: "º", ordf: "ª", deg: "°",
};

export function decodeEntities(s) {
  if (!s) return "";
  return s.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (m, e) => {
    if (e[0] === "#") {
      const code = e[1] === "x" || e[1] === "X" ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10);
      return Number.isFinite(code) ? String.fromCodePoint(code) : m;
    }
    return ENTITIES[e] ?? m;
  });
}

function stripCdata(s) {
  return (s || "").replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1");
}

export function stripHtml(s) {
  return decodeEntities(
    stripCdata(s)
      .replace(/<script[\s\S]*?<\/script>/gi, " ")
      .replace(/<style[\s\S]*?<\/style>/gi, " ")
      .replace(/<[^>]+>/g, " ")
  )
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function tag(block, names) {
  for (const name of names) {
    const re = new RegExp(`<${name}(?:\\s[^>]*)?>([\\s\\S]*?)<\\/${name}>`, "i");
    const m = block.match(re);
    if (m && m[1].trim()) return stripCdata(m[1]).trim();
  }
  return "";
}

function attr(block, tagName, attrName, filter) {
  const re = new RegExp(`<${tagName}\\b[^>]*>`, "gi");
  let m;
  while ((m = re.exec(block))) {
    const t = m[0];
    if (filter && !filter(t)) continue;
    const a = t.match(new RegExp(`${attrName}\\s*=\\s*["']([^"']+)["']`, "i"));
    if (a) return decodeEntities(a[1]);
  }
  return "";
}

function findImage(block, html) {
  let img =
    attr(block, "media:content", "url", (t) => !/medium=["'](video|audio)/i.test(t) && !/type=["'](video|audio)/i.test(t)) ||
    attr(block, "media:thumbnail", "url") ||
    attr(block, "enclosure", "url", (t) => /type=["']image/i.test(t) || /\.(jpe?g|png|webp)/i.test(t)) ||
    attr(block, "itunes:image", "href");
  if (!img && html) {
    const m = decodeEntities(stripCdata(html)).match(/<img[^>]+src=["']([^"']+)["']/i);
    if (m) img = m[1];
  }
  if (img && img.startsWith("//")) img = "https:" + img;
  if (img && !/^https?:\/\//i.test(img)) img = "";
  return img;
}

function parseDate(s) {
  if (!s) return 0;
  const t = Date.parse(s.trim());
  return Number.isFinite(t) ? t : 0;
}

export function parseFeed(xml) {
  const items = [];
  const isAtom = /<feed[\s>]/i.test(xml) && !/<rss[\s>]/i.test(xml);
  const re = isAtom ? /<entry[\s>][\s\S]*?<\/entry>/gi : /<item[\s>][\s\S]*?<\/item>/gi;
  const blocks = xml.match(re) || [];
  for (const block of blocks) {
    const title = stripHtml(tag(block, ["title"]));
    let link = "";
    if (isAtom) {
      link = attr(block, "link", "href", (t) => !/rel=["'](?!alternate)/i.test(t)) || attr(block, "link", "href");
    } else {
      link = decodeEntities(stripHtml(tag(block, ["link"]))) || tag(block, ["guid"]);
    }
    link = (link || "").trim();
    if (!title || !/^https?:\/\//i.test(link)) continue;
    const html = tag(block, ["content:encoded", "description", "summary", "content"]);
    const summary = stripHtml(html).slice(0, 400);
    const published = parseDate(tag(block, ["pubDate", "published", "updated", "dc:date"]));
    const image = findImage(block, html);
    items.push({ title: title.slice(0, 300), link, summary, image, published });
  }
  return items;
}
