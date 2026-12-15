import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info, x-device-id",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: cors });

async function hmac(value: string, secret: string) {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(value));
  return [...new Uint8Array(signature)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

function normalizePhone(value: unknown) {
  const phone = String(value ?? "").replace(/[\s().-]/g, "");
  if (!/^\+[1-9]\d{6,14}$/.test(phone)) {
    throw new Error("شماره باید با کد کشور و قالب بین‌المللی وارد شود.");
  }
  return phone;
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  const base = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!base || !anon || !service) return json({ error: "backend_not_configured" }, 503);
  if (request.headers.get("apikey") !== anon) return json({ error: "invalid_api_key" }, 401);

  const headers = {
    apikey: service,
    Authorization: "Bearer " + service,
    "Content-Type": "application/json",
  };

  try {
    const secretResponse = await fetch(base + "/rest/v1/rpc/qc_get_hmac_secret", {
      method: "POST",
      headers,
      body: "{}",
    });
    const secret = await secretResponse.json();
    if (!secretResponse.ok || typeof secret !== "string" || secret.length < 32) {
      return json({ error: "backend_not_configured" }, 503);
    }

    const ip = request.headers.get("x-forwarded-for")?.split(",")[0]?.trim()
      ?? request.headers.get("cf-connecting-ip")
      ?? "unknown";
    const ipHash = await hmac("ip:" + ip, secret);
    const limitResponse = await fetch(base + "/rest/v1/rpc/qc_consume_rate_limit", {
      method: "POST",
      headers,
      body: JSON.stringify({ p_ip_hash: ipHash }),
    });
    if (!limitResponse.ok || await limitResponse.json() !== true) {
      return json({ error: "rate_limited", message: "درخواست‌های زیادی از این اتصال ارسال شده است." }, 429);
    }

    const body = await request.json();
    const action = String(body.action ?? "");

    if (action === "health") {
      return json({ ok: true, service: "community-caller", transport: "https" });
    }

    if (!["lookup", "report", "claim", "remove_claim"].includes(action)) {
      return json({ error: "unsupported_action" }, 400);
    }

    const phone = normalizePhone(body.phone);
    const phoneHash = await hmac("phone:" + phone, secret);

    if (action === "report") {
      const deviceId = request.headers.get("x-device-id") ?? "";
      if (!/^[0-9a-f-]{36}$/i.test(deviceId)) return json({ error: "device_id_required" }, 400);
      const reporterHash = await hmac("device:" + deviceId, secret);
      const category = String(body.category ?? "");
      if (!["spam", "scam", "telemarketing", "safe"].includes(category)) {
        return json({ error: "invalid_category" }, 400);
      }

      const countUrl = base + "/rest/v1/qc_caller_reports?select=id&reporter_hash=eq."
        + reporterHash + "&created_at=gte."
        + encodeURIComponent(new Date(Date.now() - 86400000).toISOString());
      const countResponse = await fetch(countUrl, {
        headers: { ...headers, Prefer: "count=exact", Range: "0-0" },
      });
      if (!countResponse.ok) return json({ error: "report_count_failed" }, 502);
      const range = countResponse.headers.get("content-range") ?? "*/0";
      const count = Number(range.split("/")[1] ?? 0);
      if (count >= 20) return json({ error: "daily_report_limit" }, 429);

      const saveResponse = await fetch(
        base + "/rest/v1/qc_caller_reports?on_conflict=number_hash,reporter_hash",
        {
          method: "POST",
          headers: { ...headers, Prefer: "resolution=merge-duplicates,return=minimal" },
          body: JSON.stringify({
            number_hash: phoneHash,
            reporter_hash: reporterHash,
            category,
            created_at: new Date().toISOString(),
          }),
        },
      );
      if (!saveResponse.ok) return json({ error: "report_save_failed" }, 500);
    }

    if (action === "claim" || action === "remove_claim") {
      const token = (request.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
      if (!token) {
        return json({
          error: "owner_verification_required",
          message: "برای ثبت نام عمومی، ورود و تأیید پیامکی مالک شماره لازم است.",
        }, 401);
      }
      const userResponse = await fetch(base + "/auth/v1/user", {
        headers: { apikey: anon, Authorization: "Bearer " + token },
      });
      if (!userResponse.ok) return json({ error: "invalid_session" }, 401);
      const user = await userResponse.json();
      const verifiedPhone = String(user.phone ?? "").replace(/[\s().-]/g, "");
      if (!user.phone_confirmed_at || verifiedPhone !== phone) {
        return json({ error: "phone_not_verified" }, 403);
      }

      if (action === "remove_claim") {
        const deleteResponse = await fetch(
          base + "/rest/v1/qc_caller_profiles?number_hash=eq." + phoneHash
            + "&owner_user_id=eq." + user.id,
          { method: "DELETE", headers },
        );
        if (!deleteResponse.ok) return json({ error: "profile_remove_failed" }, 500);
        return json({ ok: true, message: "پروفایل عمومی حذف شد." });
      }

      const name = String(body.display_name ?? "").trim();
      if (name.length < 1 || name.length > 48) return json({ error: "invalid_display_name" }, 400);
      const saveResponse = await fetch(base + "/rest/v1/qc_caller_profiles?on_conflict=number_hash", {
        method: "POST",
        headers: { ...headers, Prefer: "resolution=merge-duplicates,return=minimal" },
        body: JSON.stringify({
          number_hash: phoneHash,
          owner_user_id: user.id,
          display_name: name,
          verified_at: new Date().toISOString(),
          updated_at: new Date().toISOString(),
        }),
      });
      if (!saveResponse.ok) return json({ error: "profile_save_failed" }, 500);
      return json({ ok: true, message: "نام عمومی فقط پس از تأیید مالکیت شماره ثبت شد." });
    }

    const since = new Date(Date.now() - 90 * 86400000).toISOString();
    const [reportsResponse, profilesResponse] = await Promise.all([
      fetch(
        base + "/rest/v1/qc_caller_reports?select=category&number_hash=eq." + phoneHash
          + "&created_at=gte." + encodeURIComponent(since),
        { headers },
      ),
      fetch(
        base + "/rest/v1/qc_caller_profiles?select=display_name,verified_at&number_hash=eq."
          + phoneHash + "&limit=1",
        { headers },
      ),
    ]);
    if (!reportsResponse.ok || !profilesResponse.ok) return json({ error: "lookup_failed" }, 502);

    const reports = await reportsResponse.json();
    const profiles = await profilesResponse.json();
    const profile = profiles[0] ?? null;
    const counts = { spam: 0, scam: 0, telemarketing: 0, safe: 0 };
    for (const row of reports) {
      if (row.category in counts) counts[row.category as keyof typeof counts]++;
    }

    const total = Object.values(counts).reduce((sum, value) => sum + value, 0);
    const negative = counts.spam + counts.scam + counts.telemarketing;
    const risk = total < 3
      ? "insufficient_data"
      : negative / total >= 0.6
      ? "reported_risk"
      : negative / total <= 0.2
      ? "mostly_safe_reports"
      : "mixed_reports";

    return json({
      ok: true,
      profile: profile ? { display_name: profile.display_name, verified_owner: true } : null,
      reputation: { reports_90d: total, ...counts, risk },
      attribution: "گزارش‌های داوطلبانه کاربران؛ اثبات هویت یا رفتار قطعی تماس‌گیرنده نیست.",
    });
  } catch (error) {
    return json({ error: error instanceof Error ? error.message : "request_failed" }, 400);
  }
});
