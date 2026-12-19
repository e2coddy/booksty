// No client-supplied endpoint, API key or user ID is trusted.
const reply = (status: number, body: unknown) => Response.json(body, {
  status, headers: { "Cache-Control": "no-store" },
});
const failure = (status: number, error: string) => reply(status, { error });
const envKey = (legacy: string, modern: string) => {
  const value = Deno.env.get(legacy);
  if (value) return value;
  try { return JSON.parse(Deno.env.get(modern) || "{}").default || ""; } catch { return ""; }
};
const boundedBody = async (req: Request) => {
  if (!req.body) throw new Error("missing body");
  const reader = req.body.getReader();
  const decoder = new TextDecoder();
  let count = 0, text = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      count += value.byteLength;
      if (count > 4096) { await reader.cancel(); throw new Error("body too large"); }
      text += decoder.decode(value, { stream: true });
    }
    return JSON.parse(text + decoder.decode());
  } finally { reader.releaseLock(); }
};
async function handle(req: Request): Promise<Response> {
  if (req.method !== "POST") return failure(405, "method_not_allowed");
  const auth = req.headers.get("Authorization") || "";
  if (!/^Bearer [A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(auth)) return failure(401, "sign_in_required");
  let body;
  try { body = await boundedBody(req); } catch { return failure(400, "invalid_body"); }
  const query = typeof body?.query === "string" ? body.query.trim() : "";
  const language = body?.language;
  if (!query || query.length > 210 || !["", "ru", "en"].includes(language)) return failure(400, "invalid_query");
  const base = Deno.env.get("SUPABASE_URL");
  const anon = envKey("SUPABASE_ANON_KEY", "SUPABASE_PUBLISHABLE_KEYS");
  const service = envKey("SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS");
  const key = Deno.env.get("GOOGLE_BOOKS_API_KEY");
  if (!base || !anon || !service || !key) return failure(503, "catalog_not_configured");
  try {
    // Independently validate every JWT, even with the legacy gateway check disabled.
    const userResponse = await fetch(base + "/auth/v1/user", { headers: { apikey: anon, Authorization: auth }, signal: AbortSignal.timeout(5000), redirect: "error" });
    if (!userResponse.ok) return failure(userResponse.status === 401 || userResponse.status === 403 ? 401 : 503, "auth_unavailable_or_invalid");
    const user = await userResponse.json();
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(user?.id || "") || user.is_anonymous === true) return failure(401, "sign_in_required");
    const headers: Record<string, string> = { apikey: service, "Content-Type": "application/json" };
    if (!service.startsWith("sb_secret_")) headers.Authorization = `Bearer ${service}`;
    const quota = await fetch(base + "/rest/v1/rpc/booksty_books_take_quota", {
      method: "POST", headers, body: JSON.stringify({ p_user: user.id }), signal: AbortSignal.timeout(5000), redirect: "error",
    });
    if (!quota.ok) return failure(503, "quota_unavailable");
    if (await quota.json() !== true) return failure(429, "daily_limit");
    const url = new URL("https://www.googleapis.com/books/v1/volumes");
    url.searchParams.set("q", query);
    url.searchParams.set("maxResults", "20");
    url.searchParams.set("printType", "books");
    url.searchParams.set("fields", "totalItems,items(id,volumeInfo(title,authors,industryIdentifiers,pageCount,imageLinks,language,publishedDate))");
    if (language) url.searchParams.set("langRestrict", language);
    const upstream = await fetch(url, { headers: { "x-goog-api-key": key }, signal: AbortSignal.timeout(8000), redirect: "error" });
    if (!upstream.ok) return failure(upstream.status === 429 ? 429 : 503, "google_unavailable");
    const data = await upstream.json();
    return reply(200, { totalItems: data.totalItems ?? 0, items: Array.isArray(data.items) ? data.items : [] });
  } catch { return failure(503, "catalog_unavailable"); }
}

const webOrigin = "https://booksty.pages.dev";
const cors = { "Access-Control-Allow-Origin": webOrigin, "Access-Control-Allow-Headers": "authorization, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS", "Vary": "Origin" };
Deno.serve(async (req: Request) => {
  const origin = req.headers.get("Origin");
  if (origin && origin !== webOrigin) return failure(403, "origin_not_allowed");
  if (req.method === "OPTIONS") return origin === webOrigin ? new Response(null, {status: 204, headers: cors}) : failure(403, "origin_not_allowed");
  const response = await handle(req);
  if (origin !== webOrigin) return response;
  const headers = new Headers(response.headers);
  for (const [key,value] of Object.entries(cors)) headers.set(key,value);
  return new Response(response.body,{status:response.status,headers});
});
