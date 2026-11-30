// Cloudflare Access check, same as site-worker/src/index.js: only Mark's own signed-in email gets in.
let cachedKeys = null, cachedAt = 0;
async function accessKeys(team) {
  if (cachedKeys && Date.now() - cachedAt < 3600e3) return cachedKeys;
  const res = await fetch(`https://${team}/cdn-cgi/access/certs`);
  if (!res.ok) throw new Error("certs");
  cachedKeys = (await res.json()).keys || [];
  cachedAt = Date.now();
  return cachedKeys;
}
function b64url(s) {
  const bin = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4));
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}
export async function verifyAccess(request, env) {
  const token = request.headers.get("cf-access-jwt-assertion");
  if (!token || !env.TEAM_DOMAIN || !env.SITE_AUD || !env.ALLOWED_EMAIL) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  try {
    const header = JSON.parse(new TextDecoder().decode(b64url(parts[0])));
    const claims = JSON.parse(new TextDecoder().decode(b64url(parts[1])));
    if (header.alg !== "RS256") return null;
    let jwk = (await accessKeys(env.TEAM_DOMAIN)).find((k) => k.kid === header.kid);
    if (!jwk) { cachedKeys = null; jwk = (await accessKeys(env.TEAM_DOMAIN)).find((k) => k.kid === header.kid); }
    if (!jwk) return null;
    const key = await crypto.subtle.importKey("jwk", { kty: jwk.kty, n: jwk.n, e: jwk.e }, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
    const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64url(parts[2]), new TextEncoder().encode(`${parts[0]}.${parts[1]}`));
    if (!ok) return null;
    const now = Math.floor(Date.now() / 1000);
    if (typeof claims.exp !== "number" || claims.exp < now) return null;
    if (claims.iss !== `https://${env.TEAM_DOMAIN}`) return null;
    const aud = Array.isArray(claims.aud) ? claims.aud : [claims.aud];
    if (!aud.includes(env.SITE_AUD)) return null;
    if (!claims.email || claims.email.toLowerCase() !== env.ALLOWED_EMAIL.toLowerCase()) return null;
    return claims;
  } catch { return null; }
}
