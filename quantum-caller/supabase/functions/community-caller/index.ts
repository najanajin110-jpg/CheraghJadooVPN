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

function phonePattern(phone: string) {
  return phone.replace(/\D/g, "").split("").join("[ .()/-]*");
}

async function lookupPublicBusinesses(phone: string, region: string) {
  const pattern = phonePattern(phone);
  const phoneTags = ["phone", "contact:phone", "mobile"];
  const businessTags = ["amenity", "shop", "office", "tourism", "craft", "healthcare"];
  const clauses = phoneTags.flatMap((phoneTag) =>
    businessTags.map((businessTag) =>
      'nwr["' + phoneTag + '"~"' + pattern + '"]["name"]["' + businessTag + '"];'
    )
  );
  const query = '[out:json][timeout:15];rel["boundary"="administrative"]["admin_level"="2"]["ISO3166-1"="' +
    region + '"]->.country;map_to_area.country->.countryArea;(' +
    clauses.map((clause) => clause.replace(/;$/, "(area.countryArea);")).join("") +
    ");out center tags 10;";
  const response = await fetch("https://overpass-api.de/api/interpreter", {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
      "User-Agent": "QuantumCaller/1.1 (public business directory lookup)",
      "Accept": "application/json",
    },
    body: "data=" + encodeURIComponent(query),
    signal: AbortSignal.timeout(18000),
  });
  if (!response.ok) throw new Error("public_directory_http_" + response.status);
  const payload = await response.json();
  if (payload.remark) throw new Error("public_directory_temporarily_unavailable");
  const elements = Array.isArray(payload.elements) ? payload.elements : [];
  const businesses = elements.map((element: any) => {
    const tags = element.tags ?? {};
    const latitude = Number(element.lat ?? element.center?.lat);
    const longitude = Number(element.lon ?? element.center?.lon);
    const address = [
      tags["addr:street"], tags["addr:housenumber"], tags["addr:city"],
      tags["addr:postcode"], tags["addr:country"],
    ].filter((part: unknown) => typeof part === "string" && part.length > 0).join(", ");
    const category = tags.amenity ?? tags.shop ?? tags.office ?? tags.tourism ?? tags.craft ?? tags.healthcare ?? "کسب‌وکار";
    return {
      name: String(tags.name ?? "").slice(0, 100),
      category: String(category).slice(0, 60),
      address: String(address).slice(0, 180),
      latitude, longitude, source: "OpenStreetMap",
    };
  }).filter((item: any) =>
    item.name && Number.isFinite(item.latitude) && Number.isFinite(item.longitude) &&
    Math.abs(item.latitude) <= 90 && Math.abs(item.longitude) <= 180
  );
  return businesses.slice(0, 10);
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  const base = Deno.env.get("SUPABASE_URL");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!base || !service) return json({ error: "backend_not_configured" }, 503);

  // Supabase now provides publishable client keys separately from legacy anon JWT keys.
  // Accept the active publishable key set and legacy anon key during migration.
  const allowedClientKeys = new Set<string>();
  const publishableKeysRaw = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS");
  if (publishableKeysRaw) {
    try {
      const parsed = JSON.parse(publishableKeysRaw) as Record<string, unknown>;
      for (const value of Object.values(parsed)) {
        if (typeof value === "string" && value.startsWith("sb_publishable_")) {
          allowedClientKeys.add(value);
        }
      }
    } catch {
      return json({ error: "backend_key_configuration_invalid" }, 503);
    }
  }
  const singlePublishableKey = Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (singlePublishableKey?.startsWith("sb_publishable_")) {
    allowedClientKeys.add(singlePublishableKey);
  }
  const legacyAnonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (legacyAnonKey) allowedClientKeys.add(legacyAnonKey);

  if (allowedClientKeys.size === 0) {
    return json({ error: "backend_key_configuration_missing" }, 503);
  }
  if (!allowedClientKeys.has(request.headers.get("apikey") ?? "")) {
    return json({ error: "invalid_api_key", message: "کلید عمومی برنامه با تنظیمات سرور مطابقت ندارد." }, 401);
  }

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

    if (!["lookup", "report", "business_lookup"].includes(action)) {
      return json({ error: "unsupported_action" }, 400);
    }

    const phone = normalizePhone(body.phone);
    const phoneHash = await hmac("phone:" + phone, secret);

    if (action === "business_lookup") {
      try {
        const region = String(body.region ?? "").toUpperCase();
        if (!/^[A-Z]{2}$/.test(region)) {
          return json({ error: "invalid_region", message: "کد کشور شماره قابل تشخیص نیست." }, 400);
        }
        const businesses = await lookupPublicBusinesses(phone, region);
        return json({
          ok: true,
          businesses,
          attribution: "اطلاعات عمومی کسب‌وکارها از OpenStreetMap؛ نبود نتیجه به معنی نبود حساب یا کسب‌وکار نیست.",
        });
      } catch (error) {
        console.error("public_directory_lookup_failed", error instanceof Error ? error.message : String(error));
        return json({
          error: "public_directory_unavailable",
          message: "فهرست عمومی کسب‌وکارها موقتاً در دسترس نیست.",
        }, 502);
      }
    }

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

    const since = new Date(Date.now() - 90 * 86400000).toISOString();
    const reportsResponse = await fetch(
      base + "/rest/v1/qc_caller_reports?select=category&number_hash=eq." + phoneHash
        + "&created_at=gte." + encodeURIComponent(since),
      { headers },
    );
    if (!reportsResponse.ok) return json({ error: "lookup_failed" }, 502);
    const reports = await reportsResponse.json();

    const counts = { spam: 0, scam: 0, telemarketing: 0, safe: 0 };
    for (const row of reports) {
      if (row.category in counts) counts[row.category as keyof typeof counts]++;
    }

    const profileResponse = await fetch(
      base + "/rest/v1/qc_caller_profiles?select=display_name,verified_at&number_hash=eq." + phoneHash
        + "&verified_at=not.is.null&limit=1",
      { headers },
    );
    if (!profileResponse.ok) return json({ error: "profile_lookup_failed" }, 502);
    const profileRows = await profileResponse.json();
    const verifiedRow = Array.isArray(profileRows) ? profileRows[0] : null;
    const profile = verifiedRow?.verified_at && typeof verifiedRow.display_name === "string"
      ? { display_name: verifiedRow.display_name, verified_owner: true }
      : null;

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
      profile,
      reputation: { reports_90d: total, ...counts, risk },
      attribution: "گزارش‌های داوطلبانه کاربران؛ اثبات هویت یا رفتار قطعی تماس‌گیرنده نیست.",
    });
  } catch (error) {
    return json({ error: error instanceof Error ? error.message : "request_failed" }, 400);
  }
});
