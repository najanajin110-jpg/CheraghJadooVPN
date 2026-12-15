import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.57.4";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info, x-device-id",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: cors });

async function hmac(value: string, secret: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(value));
  return [...new Uint8Array(signature)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
function normalizePhone(value: unknown): string {
  const phone = String(value ?? "").replace(/[\s().-]/g, "");
  if (!/^\+[1-9]\d{6,14}$/.test(phone)) throw new Error("شماره باید با کد کشور و قالب بین‌المللی وارد شود.");
  return phone;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  if (req.headers.get("apikey") !== anonKey) return json({ error: "invalid_api_key" }, 401);

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    let hmacSecret = Deno.env.get("QC_PHONE_HMAC_SECRET") ?? "";
    if (hmacSecret.length < 32) {
      const { data: storedSecret, error: secretError } = await admin.rpc("qc_get_hmac_secret");
      if (secretError || typeof storedSecret !== "string" || storedSecret.length < 32) {
        return json({ error: "backend_not_configured" }, 503);
      }
      hmacSecret = storedSecret;
    }

    const forwarded = req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ?? req.headers.get("cf-connecting-ip") ?? req.headers.get("x-real-ip") ?? "unknown";
    const ipHash = await hmac(`ip:${forwarded}`, hmacSecret);
    const { data: allowed, error: limitError } = await admin.rpc("qc_consume_rate_limit", { p_ip_hash: ipHash });
    if (limitError) throw new Error("rate_limit_unavailable");
    if (allowed !== true) return json({ error: "rate_limited", message: "درخواست‌های زیادی از این اتصال ارسال شده است." }, 429);

    const body = await req.json();
    const action = String(body.action ?? "");

    if (action === "lookup" || action === "report") {
      const phone = normalizePhone(body.phone);
      const phoneHash = await hmac(`phone:${phone}`, hmacSecret);

      if (action === "report") {
        const deviceId = req.headers.get("x-device-id") ?? "";
        if (!/^[0-9a-f-]{36}$/i.test(deviceId)) return json({ error: "device_id_required" }, 400);
        const reporterHash = await hmac(`device:${deviceId}`, hmacSecret);
        const category = String(body.category ?? "");
        if (!["spam", "scam", "telemarketing", "safe"].includes(category)) {
          return json({ error: "invalid_category" }, 400);
        }
        const { count } = await admin.from("qc_caller_reports")
          .select("id", { count: "exact", head: true })
          .eq("reporter_hash", reporterHash)
          .gte("created_at", new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString());
        if ((count ?? 0) >= 20) return json({ error: "daily_report_limit" }, 429);
        const { error } = await admin.from("qc_caller_reports").upsert({
          number_hash: phoneHash, reporter_hash: reporterHash, category, created_at: new Date().toISOString(),
        }, { onConflict: "number_hash,reporter_hash" });
        if (error) throw error;
      }

      const since = new Date(Date.now() - 90 * 24 * 60 * 60 * 1000).toISOString();
      const [{ data: reports, error: reportsError }, { data: profile, error: profileError }] = await Promise.all([
        admin.from("qc_caller_reports").select("category").eq("number_hash", phoneHash).gte("created_at", since),
        admin.from("qc_caller_profiles").select("display_name,verified_at").eq("number_hash", phoneHash).maybeSingle(),
      ]);
      if (reportsError) throw reportsError;
      if (profileError) throw profileError;
      const counts = { spam: 0, scam: 0, telemarketing: 0, safe: 0 };
      for (const item of reports ?? []) counts[item.category as keyof typeof counts]++;
      const total = Object.values(counts).reduce((a, b) => a + b, 0);
      const negative = counts.spam + counts.scam + counts.telemarketing;
      const risk = total < 3 ? "insufficient_data" : negative / total >= 0.6 ? "reported_risk" : negative / total <= 0.2 ? "mostly_safe_reports" : "mixed_reports";
      return json({
        ok: true,
        profile: profile ? { display_name: profile.display_name, verified_owner: true } : null,
        reputation: { reports_90d: total, spam: counts.spam, scam: counts.scam, telemarketing: counts.telemarketing, safe: counts.safe, risk },
        attribution: "گزارش‌های داوطلبانه کاربران؛ اثبات هویت یا رفتار قطعی تماس‌گیرنده نیست.",
      });
    }

    if (action === "claim" || action === "remove_claim") {
      const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
      if (!token) return json({ error: "owner_verification_required", message: "برای ثبت نام عمومی، ورود و تأیید پیامکی مالک شماره لازم است." }, 401);
      const authClient = createClient(supabaseUrl, anonKey, {
        auth: { persistSession: false, autoRefreshToken: false },
        global: { headers: { Authorization: `Bearer ${token}` } },
      });
      const { data: authData, error: authError } = await authClient.auth.getUser(token);
      if (authError || !authData.user) return json({ error: "invalid_session" }, 401);
      const user = authData.user;
      const phone = normalizePhone(body.phone);
      const verifiedPhone = String(user.phone ?? "").replace(/[\s().-]/g, "");
      if (!user.phone_confirmed_at || verifiedPhone !== phone) return json({ error: "phone_not_verified" }, 403);
      const phoneHash = await hmac(`phone:${phone}`, hmacSecret);
      if (action === "remove_claim") {
        const { error } = await admin.from("qc_caller_profiles").delete().eq("number_hash", phoneHash).eq("owner_user_id", user.id);
        if (error) throw error;
        return json({ ok: true, message: "پروفایل عمومی حذف شد." });
      }
      const displayName = String(body.display_name ?? "").trim();
      if (displayName.length < 1 || displayName.length > 48) return json({ error: "invalid_display_name" }, 400);
      const { error } = await admin.from("qc_caller_profiles").upsert({
        number_hash: phoneHash, owner_user_id: user.id, display_name: displayName,
        verified_at: new Date().toISOString(), updated_at: new Date().toISOString(),
      }, { onConflict: "number_hash" });
      if (error) throw error;
      return json({ ok: true, message: "نام عمومی فقط پس از تأیید مالکیت شماره ثبت شد." });
    }

    return json({ error: "unsupported_action" }, 400);
  } catch (error) {
    const message = error instanceof Error ? error.message : "request_failed";
    return json({ error: message }, 400);
  }
});
