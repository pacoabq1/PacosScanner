import json,sys,os
src=sys.argv[1]; files=sys.argv[2:]
mods={f:open(os.path.join(src,f)).read() for f in files}
print('''async () => {
  const mods = %s;
  const metadata = { main_module: "index.js", compatibility_date: "2026-11-01", observability: { enabled: true },
    bindings: [
      { type: "plain_text", name: "ALLOWED_EMAIL", text: "pacoabq@gmail.com" },
      { type: "plain_text", name: "SITE_AUD", text: "5a31deb4083fe4cae3c59d615098d2d39ee195236364eee21bf7f0faeed392d3" },
      { type: "plain_text", name: "TEAM_DOMAIN", text: "shy-base-ae7a.cloudflareaccess.com" },
      { type: "r2_bucket", name: "SCANS", bucket_name: "pacos-scans" },
      { type: "kv_namespace", name: "RECEIPTS", namespace_id: "efeba1610fd04515a99a368714b4f0ec" },
      { type: "ai", name: "AI" },
    ] };
  const form = new FormData();
  form.append("metadata", new Blob([JSON.stringify(metadata)], { type: "application/json" }));
  for (const [n, c] of Object.entries(mods)) form.append(n, new Blob([c], { type: n.endsWith(".txt") ? "text/plain" : "application/javascript+module" }), n);
  const r = await cloudflare.request({ method: "PUT", path: `/accounts/${accountId}/workers/scripts/pacos-receipts`, body: form });
  return { ok: r.success, modified: r.result && r.result.modified_on };
}''' % json.dumps(mods))
