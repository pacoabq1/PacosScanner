# pacos-receipts (Cloudflare Worker)

Adds a **🧾 Receipts** tab to the Finances section of pacosworld.com and has AI read each receipt.

- Routes: `pacosworld.com/`, `pacosworld.com/index.html*` (adds one `<script>` tag to the page with HTMLRewriter;
  nothing on the home PC changes) and `pacosworld.com/api/receipts*` (the API and the tab's script).
- Receipts are the scans in R2 bucket `pacos-scans` whose folder name contains "receipt", plus any scan marked
  "Count as a receipt". What the AI read, and Mark's edits, are kept in KV `pacos-receipts` under `rec:<scan key>`.
- Reading: the browser pulls the page picture out of the scanner PDF and turns it into a JPEG (keeps the Worker
  under the Free plan CPU limit); `POST /api/receipts/read` sends it to Workers AI
  (`@cf/qwen/qwen3.8-27b`, fallback `@cf/meta/llama-4-scout-17b-16e-instruct`), which fits the free daily allowance.
- Sign-in: only Mark's Cloudflare Access sign-in for the "Paco's Home Page" app (see `src/access.js`).

API (all under `/api/receipts`): `GET /` list, `GET /ui.js`, `GET /file?key=`, `POST /read?key=`,
`PUT /data?key=` (edits, `checked`, or `{includeOnly:true}`), `DELETE /data?key=`.

- Atelier theme: on every page it serves (`/`, `/index.html*`, `/links*`), the Worker also adds `src/theme.txt`
  inline after `theme.js`. It adds an "Atelier" choice to the Settings theme picker and paints it only when that
  theme is chosen, or for a look without saving: `pacosworld.com/index.html?theme-preview=atelier`.

Deploy: `python3 tools/deploy-gen.py src index.js access.js ui.txt theme.txt` prints code for the Cloudflare API
(`PUT /accounts/{id}/workers/scripts/pacos-receipts`); the `.txt` files go up as text modules.

Undo: delete the four routes above in the pacosworld.com zone; the site goes back to exactly what IIS serves.
