const ARABIC_COUNTRIES = new Set([
  "SA", "AE", "EG", "QA", "KW", "BH", "OM", "JO", "LB", "IQ", "SY",
  "YE", "PS", "LY", "TN", "DZ", "MA", "SD", "MR", "SO", "DJ", "KM",
]);

const CHINESE_COUNTRIES = new Set(["CN", "TW", "HK", "MO"]);

function countryToLang(country) {
  const code = (country || "").toUpperCase();
  if (CHINESE_COUNTRIES.has(code)) return "zh";
  if (code === "JP") return "ja";
  if (code === "KR") return "ko";
  if (ARABIC_COUNTRIES.has(code)) return "ar";
  if (code) return "en";
  return "";
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const country = (request.cf && request.cf.country ? String(request.cf.country) : "").toUpperCase();
    const lang = countryToLang(country);

    if (url.pathname === "/api/geo") {
      return new Response(
        JSON.stringify({ country: country || "UNKNOWN", lang: lang || "en" }),
        {
          headers: {
            "content-type": "application/json; charset=utf-8",
            "cache-control": "no-store",
            "vary": "CF-IPCountry",
          },
        },
      );
    }

    if (url.pathname.startsWith("/downloads/") && url.pathname.endsWith(".apk")) {
      const asset = await env.ASSETS.fetch(request);
      const headers = new Headers(asset.headers);
      headers.set("Content-Type", "application/vnd.android.package-archive");
      headers.set("Content-Disposition", "attachment");
      headers.set("Cache-Control", "public, max-age=0, must-revalidate");
      return new Response(asset.body, {
        status: asset.status,
        statusText: asset.statusText,
        headers,
      });
    }

    const response = await env.ASSETS.fetch(request);
    const contentType = response.headers.get("content-type") || "";
    const isLanding =
      url.pathname === "/" ||
      url.pathname === "/index.html" ||
      url.pathname === "/index";

    if (isLanding && contentType.includes("text/html")) {
      const html = await response.text();
      const geoScript = `<script>window.__GLASSPORT_GEO__=${JSON.stringify({ country, lang })};</script>`;
      const injected = html.includes("</head>")
        ? html.replace("</head>", `${geoScript}\n</head>`)
        : geoScript + html;
      const headers = new Headers(response.headers);
      headers.set("Cache-Control", "private, no-store");
      headers.set("Vary", "CF-IPCountry");
      headers.delete("content-length");
      return new Response(injected, {
        status: response.status,
        statusText: response.statusText,
        headers,
      });
    }

    return response;
  },
};
