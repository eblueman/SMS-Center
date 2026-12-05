const OWNER = "eblueman";
const REPO = "SMS-Center";
const API = "https://api.github.com";
const CACHE_SECONDS = 60;

const securityHeaders = {
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "strict-origin-when-cross-origin",
  "X-Frame-Options": "DENY",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
  "Content-Security-Policy": "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
};

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method !== "GET" && request.method !== "HEAD") {
      return new Response("Method Not Allowed", { status: 405, headers: { Allow: "GET, HEAD" } });
    }
    if (url.pathname === "/health") {
      return new Response("ok", { headers: { ...securityHeaders, "Cache-Control": "no-store" } });
    }
    if (url.pathname === "/api/dashboard") {
      try {
        const data = await getDashboardData(ctx);
        return json(data, 200, { "Cache-Control": "public, max-age=30, s-maxage=60, stale-while-revalidate=120" });
      } catch {
        return json({ error: "دریافت اطلاعات GitHub موقتاً ناموفق بود. چند لحظه دیگر دوباره تلاش کنید." }, 502, { "Cache-Control": "no-store" });
      }
    }
    if (url.pathname === "/" || url.pathname === "/index.html") {
      return new Response(request.method === "HEAD" ? null : PAGE, {
        headers: {
          ...securityHeaders,
          "Content-Type": "text/html; charset=utf-8",
          "Cache-Control": "public, max-age=300",
        },
      });
    }
    return new Response("Not Found", { status: 404, headers: securityHeaders });
  },
};

function json(value, status = 200, extra = {}) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...securityHeaders, "Content-Type": "application/json; charset=utf-8", ...extra },
  });
}

async function github(path, ctx) {
  const cacheKey = new Request("https://sms-center-dashboard-cache.invalid/" + path);
  const cache = caches.default;
  const cached = await cache.match(cacheKey);
  if (cached) return cached.json();

  const response = await fetch(API + path, {
    headers: {
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": "SMS-Center-Project-Dashboard",
    },
    cf: { cacheTtl: CACHE_SECONDS, cacheEverything: true },
  });
  if (!response.ok) throw new Error("GitHub API returned " + response.status);
  const payload = await response.json();
  const stored = new Response(JSON.stringify(payload), {
    headers: { "Content-Type": "application/json", "Cache-Control": "public, max-age=60" },
  });
  ctx.waitUntil(cache.put(cacheKey, stored));
  return payload;
}

async function getDashboardData(ctx) {
  const base = "/repos/" + OWNER + "/" + REPO;
  const [issuesRaw, pullsRaw, runsRaw, repo] = await Promise.all([
    github(base + "/issues?state=open&per_page=100", ctx),
    github(base + "/pulls?state=open&per_page=100", ctx),
    github(base + "/actions/runs?per_page=8", ctx),
    github(base, ctx),
  ]);

  const issues = issuesRaw
    .filter((item) => !item.pull_request)
    .map((item) => ({
      number: item.number,
      title: item.title,
      url: item.html_url,
      updatedAt: item.updated_at,
      labels: (item.labels || []).map((label) => label.name).slice(0, 4),
      state: item.state,
    }));

  const pulls = pullsRaw.map((item) => ({
    number: item.number,
    title: item.title,
    url: item.html_url,
    updatedAt: item.updated_at,
    draft: Boolean(item.draft),
    head: item.head?.ref || "",
    state: item.state,
  }));

  const runs = (runsRaw.workflow_runs || []).map((run) => ({
    id: run.id,
    name: run.name,
    title: run.display_title,
    url: run.html_url,
    status: run.status,
    conclusion: run.conclusion,
    branch: run.head_branch,
    updatedAt: run.updated_at,
    event: run.event,
  }));

  const latest = runs.find((run) => run.name === "Android CI") || runs[0] || null;
  return {
    repository: {
      name: repo.full_name,
      url: repo.html_url,
      description: repo.description,
      defaultBranch: repo.default_branch,
      stars: repo.stargazers_count,
      forks: repo.forks_count,
      updatedAt: repo.updated_at,
      pushedAt: repo.pushed_at,
    },
    summary: {
      openIssues: issues.length,
      openPullRequests: pulls.length,
      latestCi: latest ? {
        status: latest.status,
        conclusion: latest.conclusion,
        name: latest.name,
        title: latest.title,
        url: latest.url,
        branch: latest.branch,
        updatedAt: latest.updatedAt,
      } : null,
    },
    issues: issues.slice(0, 12),
    pullRequests: pulls.slice(0, 10),
    workflowRuns: runs,
    generatedAt: new Date().toISOString(),
    refreshSeconds: CACHE_SECONDS,
  };
}

const PAGE = String.raw`<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#101827">
<meta name="description" content="داشبورد زنده وضعیت توسعه پروژه SMS Center">
<title>SMS Center | داشبورد پروژه</title>
<style>
:root{color-scheme:dark;--bg:#0b1220;--panel:#121d2e;--panel2:#172438;--line:#26364d;--text:#e8eef8;--muted:#9aabc2;--blue:#77a9ff;--green:#42c99a;--red:#ff7777;--amber:#f2bd62}
*{box-sizing:border-box}body{margin:0;background:radial-gradient(ellipse at 80% -20%,#1d3556 0,transparent 42%),var(--bg);color:var(--text);font-family:Tahoma,"Segoe UI",sans-serif;line-height:1.7}
a{color:var(--blue);text-decoration:none}a:hover{text-decoration:underline}.wrap{max-width:1180px;margin:auto;padding:28px 20px 56px}
header{display:flex;align-items:flex-start;justify-content:space-between;gap:20px;margin-bottom:26px}.eyebrow{color:var(--blue);font-size:12px;letter-spacing:.08em;font-weight:700}
h1{font-size:clamp(25px,4vw,36px);line-height:1.3;margin:5px 0}.subtitle{color:var(--muted);margin:5px 0 0}.actions{display:flex;gap:10px;align-items:center;flex-wrap:wrap}
.btn{border:1px solid var(--line);border-radius:11px;background:var(--panel);color:var(--text);padding:9px 14px;font:inherit;cursor:pointer}.btn:hover{background:var(--panel2)}
.statusline{display:flex;align-items:center;gap:8px;color:var(--muted);font-size:12px;margin:12px 0 20px}.dot{width:8px;height:8px;border-radius:50%;background:var(--green);display:inline-block}.grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px}
.card{background:linear-gradient(145deg,var(--panel),#101a29);border:1px solid var(--line);border-radius:16px;padding:18px;min-width:0;box-shadow:0 12px 35px #0002}
.metric-label{color:var(--muted);font-size:13px}.metric{font-size:32px;font-weight:800;line-height:1.25;margin:8px 0 2px;font-variant-numeric:tabular-nums}.metric-note{font-size:12px;color:var(--muted)}
.section{margin-top:22px}.section-head{display:flex;justify-content:space-between;align-items:center;gap:12px;margin:0 2px 12px}.section h2{font-size:17px;margin:0}.section-head a{font-size:12px}
.two{display:grid;grid-template-columns:1fr 1fr;gap:14px}.list{display:grid;gap:9px}.item{padding:13px 14px;background:var(--panel2);border:1px solid #26364d;border-radius:12px;min-width:0}.item-title{font-size:14px;font-weight:700;overflow-wrap:anywhere}.meta{display:flex;gap:10px;flex-wrap:wrap;color:var(--muted);font-size:11px;margin-top:6px}.tag{display:inline-block;border:1px solid var(--line);border-radius:20px;padding:1px 8px;color:var(--muted);font-size:10px}
.ci{display:flex;align-items:center;gap:12px}.ci-icon{width:38px;height:38px;border-radius:12px;display:grid;place-items:center;background:var(--panel2);font-size:19px;flex:none}.ci-title{font-weight:700}.ci-sub{font-size:12px;color:var(--muted);overflow-wrap:anywhere}.good{color:var(--green)}.bad{color:var(--red)}.warn{color:var(--amber)}
.empty,.loading{color:var(--muted);padding:18px;text-align:center}.foot{color:var(--muted);font-size:11px;margin-top:26px;border-top:1px solid var(--line);padding-top:14px;display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap}
.skeleton{height:80px;border-radius:12px;background:linear-gradient(90deg,var(--panel2),#203149,var(--panel2));background-size:200% 100%;animation:shimmer 1.4s infinite}@keyframes shimmer{to{background-position:-200% 0}}
@media(max-width:850px){.grid{grid-template-columns:repeat(2,minmax(0,1fr))}}@media(max-width:620px){.wrap{padding:20px 13px 38px}header{display:block}.actions{margin-top:14px}.two{grid-template-columns:1fr}.metric{font-size:28px}}
@media(prefers-reduced-motion:reduce){*{animation:none!important;scroll-behavior:auto!important}}
</style>
</head>
<body>
<div class="wrap">
<header>
<div><div class="eyebrow">PROJECT CONTROL CENTER</div><h1>داشبورد پروژه SMS Center</h1><p class="subtitle">نمای زنده توسعه، وظایف، بازبینی‌ها و وضعیت CI</p></div>
<div class="actions"><a class="btn" href="https://github.com/eblueman/SMS-Center" target="_blank" rel="noopener noreferrer">مخزن GitHub ↗</a><button class="btn" id="refresh" type="button">به‌روزرسانی</button></div>
</header>
<div class="statusline"><span class="dot" id="healthDot"></span><span id="statusText" role="status" aria-live="polite">در حال دریافت داده‌ها از GitHub…</span></div>
<section class="grid" aria-label="خلاصه پروژه">
<div class="card"><div class="metric-label">Issueهای باز</div><div class="metric" id="issuesCount">—</div><div class="metric-note">موارد پیگیری و توسعه</div></div>
<div class="card"><div class="metric-label">Pull Requestهای باز</div><div class="metric" id="prsCount">—</div><div class="metric-note">در انتظار بررسی یا ادغام</div></div>
<div class="card"><div class="metric-label">آخرین وضعیت CI</div><div class="metric" id="ciMetric">—</div><div class="metric-note" id="ciNote">آخرین اجرای GitHub Actions</div></div>
<div class="card"><div class="metric-label">ستاره‌های مخزن</div><div class="metric" id="starsCount">—</div><div class="metric-note" id="branchNote">شاخه پیش‌فرض: —</div></div>
</section>
<section class="section card">
<div class="section-head"><h2>آخرین اجرای CI</h2><a href="https://github.com/eblueman/SMS-Center/actions" target="_blank" rel="noopener noreferrer">همه اجراها ↗</a></div>
<div id="ciDetails" class="loading">در حال بارگذاری…</div>
</section>
<div class="two section">
<section class="card"><div class="section-head"><h2>Issueهای باز</h2><a href="https://github.com/eblueman/SMS-Center/issues" target="_blank" rel="noopener noreferrer">مشاهده همه ↗</a></div><div class="list" id="issuesList"><div class="skeleton"></div></div></section>
<section class="card"><div class="section-head"><h2>Pull Requestهای باز</h2><a href="https://github.com/eblueman/SMS-Center/pulls" target="_blank" rel="noopener noreferrer">مشاهده همه ↗</a></div><div class="list" id="prsList"><div class="skeleton"></div></div></section>
</div>
<section class="section card"><div class="section-head"><h2>تاریخچه اخیر GitHub Actions</h2><a href="https://github.com/eblueman/SMS-Center/actions" target="_blank" rel="noopener noreferrer">GitHub Actions ↗</a></div><div class="list" id="runsList"><div class="skeleton"></div></div></section>
<footer class="foot"><span>منبع داده: GitHub REST API · فقط خواندنی · بدون دسترسی نوشتن به مخزن</span><span id="updatedAt">آخرین دریافت: —</span></footer>
</div>
<script>
const $ = (id) => document.getElementById(id);
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const date = (v) => v ? new Intl.DateTimeFormat("fa-IR",{dateStyle:"medium",timeStyle:"short"}).format(new Date(v)) : "نامشخص";
function ciState(run) {
 if (!run) return {label:"بدون اجرا", cls:"warn", icon:"…"};
 if (run.status !== "completed") return {label:"در حال اجرا",cls:"warn",icon:"◷"};
 if (run.conclusion === "success") return {label:"موفق",cls:"good",icon:"✓"};
 if (run.conclusion === "failure") return {label:"ناموفق",cls:"bad",icon:"×"};
 return {label:run.conclusion || "پایان‌یافته",cls:"warn",icon:"!"};
}
function itemHTML(item, kind) {
 const label = kind === "issue" ? "Issue" : (item.draft ? "Draft PR" : "Pull Request");
 const tags = (item.labels || []).map(x => '<span class="tag">'+esc(x)+'</span>').join("");
 return '<article class="item"><a class="item-title" href="'+esc(item.url)+'" target="_blank" rel="noopener noreferrer">#'+esc(item.number)+' · '+esc(item.title)+'</a><div class="meta"><span>'+label+'</span><span>به‌روزرسانی: '+esc(date(item.updatedAt))+'</span>'+tags+'</div></article>';
}
async function load() {
 $("refresh").disabled = true;
 $("statusText").textContent = "در حال همگام‌سازی با GitHub…";
 try {
  const response = await fetch("/api/dashboard",{headers:{Accept:"application/json"},cache:"no-store"});
  if (!response.ok) throw new Error("HTTP "+response.status);
  const data = await response.json();
  $("issuesCount").textContent = data.summary.openIssues;
  $("prsCount").textContent = data.summary.openPullRequests;
  $("starsCount").textContent = data.repository.stars;
  $("branchNote").textContent = "شاخه پیش‌فرض: "+data.repository.defaultBranch;
  const ci = ciState(data.summary.latestCi);
  $("ciMetric").textContent = ci.label;
  $("ciMetric").className = "metric "+ci.cls;
  $("ciNote").textContent = data.summary.latestCi ? data.summary.latestCi.name : "اجرایی ثبت نشده";
  const latest = data.summary.latestCi;
  $("ciDetails").innerHTML = latest ? '<div class="ci"><div class="ci-icon '+ci.cls+'">'+ci.icon+'</div><div><div class="ci-title">'+esc(latest.title || latest.name)+' · <span class="'+ci.cls+'">'+ci.label+'</span></div><div class="ci-sub">شاخه: '+esc(latest.branch)+' · '+esc(date(latest.updatedAt))+'</div><a href="'+esc(latest.url)+'" target="_blank" rel="noopener noreferrer">جزئیات اجرای CI ↗</a></div></div>' : '<div class="empty">هنوز اجرای CI ثبت نشده است.</div>';
  $("issuesList").innerHTML = data.issues.length ? data.issues.map(x=>itemHTML(x,"issue")).join("") : '<div class="empty">Issue بازی وجود ندارد.</div>';
  $("prsList").innerHTML = data.pullRequests.length ? data.pullRequests.map(x=>itemHTML(x,"pr")).join("") : '<div class="empty">Pull Request بازی وجود ندارد.</div>';
  $("runsList").innerHTML = data.workflowRuns.length ? data.workflowRuns.map(run => {const s=ciState(run);return '<article class="item"><div class="item-title"><span class="'+s.cls+'">'+s.icon+' '+s.label+'</span> · '+esc(run.title || run.name)+'</div><div class="meta"><span>'+esc(run.name)+'</span><span>شاخه: '+esc(run.branch)+'</span><span>'+esc(date(run.updatedAt))+'</span><a href="'+esc(run.url)+'" target="_blank" rel="noopener noreferrer">جزئیات ↗</a></div></article>'}).join("") : '<div class="empty">اجرایی برای نمایش وجود ندارد.</div>';
  $("updatedAt").textContent = "آخرین دریافت: "+date(data.generatedAt);
  $("statusText").textContent = "اطلاعات با موفقیت دریافت شد · تازه‌سازی خودکار هر ۶۰ ثانیه";
  $("healthDot").style.background = "var(--green)";
 } catch (error) {
  $("statusText").textContent = "دریافت اطلاعات ناموفق بود؛ برای تلاش مجدد روی به‌روزرسانی بزنید.";
  $("healthDot").style.background = "var(--red)";
  $("ciDetails").textContent = "اتصال به GitHub برقرار نشد.";
 } finally { $("refresh").disabled = false; }
}
$("refresh").addEventListener("click",load);
load();
setInterval(load,60000);
</script>
</body>
</html>`;

export { getDashboardData };