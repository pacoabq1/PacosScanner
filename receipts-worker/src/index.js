/**
 * Receipts for pacosworld.com (Finances > Receipts).
 *
 * Runs on Cloudflare, beside the pacos-scans upload Worker. It never changes the files on the home PC:
 *  - On the home page (/ and /index.html) it adds one <script> tag that loads /api/receipts/ui.js,
 *    which puts a "Receipts" tab in the Finances section.
 *  - On every page it routes (home and /links/) it adds the "Atelier" site theme inline (theme.txt), as one
 *    more choice in Settings > Site theme. Preview it without saving with ?theme-preview=atelier.
 *  - /api/receipts/* lists the scans in any folder whose name has "receipt" in it (R2 bucket pacos-scans),
 *    opens a scan, has Workers AI read a receipt's pictures, and keeps the results in KV (pacos-receipts),
 *    so they are the same on every device.
 * Only Mark's own Access sign-in (Paco's Home Page app) gets in; see access.js.
 */
import { verifyAccess } from "./access.js";
import UI from "./ui.txt";
import THEME from "./theme.txt";

const UI_VERSION = "2026-11-29b";
const MODELS = ["@cf/qwen/qwen3.8-27b", "@cf/meta/llama-4-scout-17b-16e-instruct"];
const CATEGORIES = ["Groceries", "Pet supplies", "Household", "Health & beauty", "Dining out", "Gas & auto", "Clothing", "Electronics", "Entertainment", "Gifts", "Medical", "Other"];

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (!url.pathname.startsWith("/api/receipts")) return addScript(request);
    const who = await verifyAccess(request, env);
    if (!who) return json({ error: "not signed in" }, 401);
    const p = url.pathname.slice("/api/receipts".length) || "/";
    try {
      if (p === "/ui.js" && request.method === "GET") {
        return new Response(UI.replace("__CATEGORIES__", JSON.stringify(CATEGORIES)), {
          headers: { "content-type": "application/javascript; charset=utf-8", "cache-control": "private, max-age=300" },
        });
      }
      if (p === "/" && request.method === "GET") return json(await list(env));
      const key = url.searchParams.get("key") || "";
      if (!validKey(key)) return json({ error: "bad key" }, 400);
      if (p === "/file" && request.method === "GET") {
        const obj = await env.SCANS.get(key);
        if (!obj) return json({ error: "not found" }, 404);
        return new Response(obj.body, {
          headers: {
            "content-type": "application/pdf",
            "content-disposition": `inline; filename*=UTF-8''${encodeURIComponent(key.split("/").pop())}`,
            "cache-control": "private, no-store",
          },
        });
      }
      if (request.method !== "GET") {
        const origin = request.headers.get("Origin");
        if (origin && origin !== url.origin) return json({ error: "wrong origin" }, 403);
      }
      if (p === "/read" && request.method === "POST") return json(await read(request, env, key));
      if (p === "/data" && request.method === "PUT") return json(await saveEdit(request, env, key));
      if (p === "/data" && request.method === "DELETE") { await env.RECEIPTS.delete("rec:" + key); return json({ ok: true }); }
      return json({ error: "not found" }, 404);
    } catch (e) {
      console.log("receipts error", e && e.stack || String(e));
      return json({ error: "server error", detail: String(e && e.message || e).slice(0, 300) }, 500);
    }
  },
};

/* ---------- pages: add the Atelier theme everywhere, and the Receipts script on the home page ---------- */
async function addScript(request) {
  const url = new URL(request.url);
  const isPage = request.method === "GET" && (request.headers.get("accept") || "").includes("text/html");
  let req = request;
  if (isPage) {
    // Ask the PC for the full page every time, so the browser never keeps an old copy without the current tags.
    const h = new Headers(request.headers);
    h.delete("if-none-match");
    h.delete("if-modified-since");
    req = new Request(request, { headers: h });
  }
  const res = await fetch(req);
  try {
    if (request.method !== "GET" || !(res.headers.get("content-type") || "").includes("text/html")) return res;
    const home = url.pathname === "/" || url.pathname.startsWith("/index.html");
    // The theme goes inline right after theme.js (the last tag in <head>), so it can paint before the page shows.
    let tags = `<script id="pw-atelier">${THEME}</script>`;
    if (home) tags += `<script src="/api/receipts/ui.js?v=${UI_VERSION}" defer></script>`;
    const out = new Response(new HTMLRewriter().on("head", { element(el) { el.append(tags, { html: true }); } }).transform(res).body, res);
    out.headers.set("cache-control", "no-cache");
    out.headers.delete("etag");
    out.headers.delete("last-modified");
    return out;
  } catch {
    return res;
  }
}

/* ---------- list ---------- */
function validKey(k) {
  return typeof k === "string" && k.length > 4 && k.length <= 600 && /\.pdf$/i.test(k) && !k.split("/").some((p) => !p || p === "." || p === "..");
}
const isReceiptFolder = (key) => key.includes("/") && /receipt/i.test(key.split("/").slice(0, -1).join("/"));

async function list(env) {
  const objs = [];
  let cursor;
  do {
    const page = await env.SCANS.list({ cursor, limit: 1000 });
    for (const o of page.objects) objs.push(o);
    cursor = page.truncated ? page.cursor : undefined;
  } while (cursor && objs.length < 5000);
  const recs = {};
  let c2;
  do {
    const page = await env.RECEIPTS.list({ prefix: "rec:", cursor: c2 });
    await Promise.all(page.keys.map(async (k) => { recs[k.name.slice(4)] = await env.RECEIPTS.get(k.name, "json"); }));
    c2 = page.list_complete ? undefined : page.cursor;
  } while (c2);
  const receipts = objs
    .filter((o) => isReceiptFolder(o.key) || (recs[o.key] && recs[o.key].include))
    .map((o) => ({ key: o.key, name: o.key.split("/").pop().replace(/\.pdf$/i, ""), folder: o.key.split("/").slice(0, -1).join("/"), size: o.size, uploaded: o.uploaded, data: recs[o.key] || null }))
    .sort((a, b) => ((b.data && b.data.date) || b.uploaded.toISOString?.() || "").localeCompare((a.data && a.data.date) || a.uploaded.toISOString?.() || ""));
  const others = objs.filter((o) => !receipts.some((r) => r.key === o.key)).map((o) => ({ key: o.key, uploaded: o.uploaded }));
  return { receipts, others, categories: CATEGORIES };
}

/* ---------- AI reading ---------- */
const PROMPT = `You are reading a photo of a store receipt for a personal budget. Read it carefully, line by line.
Answer with JSON only, no other words, in exactly this shape:
{"store":"store name as printed","location":"city, state if printed","date":"YYYY-MM-DD","time":"HH:MM 24-hour or empty",
"items":[{"name":"item as printed, expanded to plain words if the abbreviation is obvious","qty":1,"price":0.00,"category":"one of CATEGORIES"}],
"subtotal":0.00,"tax":0.00,"total":0.00,"payment":"card brand or Cash, never any card digits","category":"main category of the whole receipt","unclear":["anything you could not read for sure"]}
Rules: price is the line amount printed on the receipt (after any quantity). One entry per printed line; repeat identical lines as separate entries.
Discounts or coupons are items with a negative price. Use null for anything not printed. Never invent items. CATEGORIES: `;

async function read(request, env, key) {
  if (!(await env.SCANS.head(key))) return { error: "scan not found" };
  const form = await request.formData();
  const pics = form.getAll("page").filter((f) => f && typeof f.arrayBuffer === "function").slice(0, 3);
  if (!pics.length) return { error: "no pictures sent" };
  const content = [{ type: "text", text: PROMPT + CATEGORIES.join(", ") }];
  for (const f of pics) {
    const buf = new Uint8Array(await f.arrayBuffer());
    if (buf.length > 4 * 1024 * 1024 || buf[0] !== 0xff || buf[1] !== 0xd8) return { error: "pictures must be JPEG under 4 MB" };
    content.push({ type: "image_url", image_url: { url: "data:image/jpeg;base64," + b64(buf) } });
  }
  let out = null, model = null, lastErr = "";
  for (const m of MODELS) {
    try {
      const r = await env.AI.run(m, { messages: [{ role: "user", content }], max_tokens: 3000, temperature: 0 });
      const text = typeof r === "string" ? r : r.response ?? r.choices?.[0]?.message?.content ?? JSON.stringify(r);
      out = parseJson(typeof text === "string" ? text : JSON.stringify(text));
      if (out) { model = m; break; }
      lastErr = "no JSON in answer: " + String(text).slice(0, 200);
    } catch (e) {
      lastErr = String(e && e.message || e).slice(0, 300);
      console.log("model failed", m, lastErr);
    }
  }
  const prev = (await env.RECEIPTS.get("rec:" + key, "json")) || {};
  if (!out) {
    const rec = { ...prev, status: "failed", error: lastErr, readAt: new Date().toISOString() };
    await env.RECEIPTS.put("rec:" + key, JSON.stringify(rec));
    return { ok: false, data: rec };
  }
  const clean = tidy(out);
  const rec = { ...clean, include: prev.include, status: "read", checked: false, readAt: new Date().toISOString(), model, ai: clean, problems: problems(clean) };
  await env.RECEIPTS.put("rec:" + key, JSON.stringify(rec));
  return { ok: true, data: rec };
}

function parseJson(text) {
  text = text.replace(/<think>[\s\S]*?<\/think>/g, "");
  const s = text.indexOf("{"), e = text.lastIndexOf("}");
  if (s < 0 || e <= s) return null;
  try { return JSON.parse(text.slice(s, e + 1)); } catch { return null; }
}
const num = (v) => { if (v === null || v === undefined || v === "") return null; const n = Number(String(v).replace(/[$,\s]/g, "")); return Number.isFinite(n) ? Math.round(n * 100) / 100 : null; };
const str = (v, n = 120) => (v === null || v === undefined ? "" : String(v).replace(/[\u0000-\u001f]/g, " ").trim().slice(0, n));
const cat = (v) => CATEGORIES.find((c) => c.toLowerCase() === str(v).toLowerCase()) || "Other";

function tidy(o) {
  const items = (Array.isArray(o.items) ? o.items : []).slice(0, 200).map((it) => ({
    name: str(it && it.name, 80) || "Item", qty: num(it && it.qty) || 1, price: num(it && it.price), category: cat(it && it.category),
  }));
  const date = /^\d{4}-\d{2}-\d{2}$/.test(str(o.date)) ? str(o.date) : "";
  return {
    store: str(o.store, 80), location: str(o.location, 80), date, time: str(o.time, 8), items,
    subtotal: num(o.subtotal), tax: num(o.tax), total: num(o.total),
    payment: str(o.payment, 30).replace(/\d{3,}/g, "").trim(), category: cat(o.category),
    unclear: (Array.isArray(o.unclear) ? o.unclear : []).map((u) => str(u, 120)).filter(Boolean).slice(0, 10),
  };
}
function problems(r) {
  const p = [];
  if (!r.store) p.push("Store name missing");
  if (!r.date) p.push("Date missing");
  if (r.total === null) p.push("Total missing");
  const sum = Math.round(r.items.reduce((a, it) => a + (it.price || 0), 0) * 100) / 100;
  if (r.subtotal !== null && Math.abs(sum - r.subtotal) > 0.02) p.push(`Items add up to $${sum.toFixed(2)}, receipt subtotal says $${r.subtotal.toFixed(2)}`);
  if (r.subtotal !== null && r.total !== null && Math.abs(r.subtotal + (r.tax || 0) - r.total) > 0.02) p.push("Subtotal plus tax doesn't equal the total");
  if (r.items.some((it) => it.price === null)) p.push("Some item prices missing");
  if (r.unclear.length) p.push("AI wasn't sure about: " + r.unclear.join("; "));
  return p;
}

/* ---------- Mark's edits ---------- */
async function saveEdit(request, env, key) {
  const body = await request.json();
  const prev = (await env.RECEIPTS.get("rec:" + key, "json")) || {};
  if (body.includeOnly !== undefined) {
    const rec = { ...prev, include: !!body.includeOnly };
    await env.RECEIPTS.put("rec:" + key, JSON.stringify(rec));
    return { ok: true, data: rec };
  }
  const clean = tidy(body);
  const rec = { ...prev, ...clean, status: prev.status === "read" || prev.status === "edited" ? "edited" : "manual", checked: !!body.checked, editedAt: new Date().toISOString(), note: str(body.note, 300) };
  rec.problems = problems(rec);
  await env.RECEIPTS.put("rec:" + key, JSON.stringify(rec));
  return { ok: true, data: rec };
}

function b64(bytes) {
  let s = "";
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
}
function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
}
