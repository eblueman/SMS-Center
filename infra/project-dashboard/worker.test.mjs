import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const source = await readFile(new URL("./worker.js", import.meta.url), "utf8");
const moduleUrl = "data:text/javascript;base64," + Buffer.from(source).toString("base64");
const { default: worker } = await import(moduleUrl);

test("health endpoint returns 200 and no-store", async () => {
  const response = await worker.fetch(new Request("https://dashboard.test/health"), {}, { waitUntil() {} });
  assert.equal(response.status, 200);
  assert.equal(await response.text(), "ok");
  assert.equal(response.headers.get("cache-control"), "no-store");
});

test("homepage serves Persian RTL HTML with security headers", async () => {
  const response = await worker.fetch(new Request("https://dashboard.test/"), {}, { waitUntil() {} });
  const html = await response.text();
  assert.equal(response.status, 200);
  assert.match(html, /<html lang="fa" dir="rtl">/);
  assert.equal(response.headers.get("x-content-type-options"), "nosniff");
  assert.equal(response.headers.get("x-frame-options"), "DENY");
});

test("write methods are rejected", async () => {
  const response = await worker.fetch(new Request("https://dashboard.test/", { method: "POST" }), {}, { waitUntil() {} });
  assert.equal(response.status, 405);
  assert.equal(response.headers.get("allow"), "GET, HEAD");
});

test("dashboard API returns normalized public GitHub data", async () => {
  const originalFetch = globalThis.fetch;
  const originalCaches = globalThis.caches;
  const calls = [];
  globalThis.caches = { default: { async match() { return null; }, async put() {} } };
  globalThis.fetch = async (url) => {
    calls.push(String(url));
    const path = new URL(String(url)).pathname;
    let payload;
    if (path.endsWith("/issues")) {
      payload = [
        { number: 7, title: "Public issue", html_url: "https://github.com/eblueman/SMS-Center/issues/7", updated_at: "2026-12-01T00:00:00Z", labels: [], state: "open" },
        { number: 8, title: "PR issue wrapper", pull_request: { url: "https://api.github.com/repos/eblueman/SMS-Center/pulls/8" } },
      ];
    } else if (path.endsWith("/pulls")) {
      payload = [{ number: 8, title: "Public PR", html_url: "https://github.com/eblueman/SMS-Center/pull/8", updated_at: "2026-12-02T00:00:00Z", draft: true, head: { ref: "feature/test" }, state: "open" }];
    } else if (path.endsWith("/actions/runs")) {
      payload = { workflow_runs: [
        { id: 100, name: "Project Dashboard CI", display_title: "Dashboard tests", html_url: "https://github.com/eblueman/SMS-Center/actions/runs/100", status: "completed", conclusion: "success", head_branch: "feat/public-project-dashboard", updated_at: "2026-12-04T00:00:00Z", event: "pull_request" },
        { id: 99, name: "Android CI", display_title: "Android app tests", html_url: "https://github.com/eblueman/SMS-Center/actions/runs/99", status: "completed", conclusion: "failure", head_branch: "main", updated_at: "2026-12-03T00:00:00Z", event: "push" }
      ] };
    } else {
      payload = { full_name: "eblueman/SMS-Center", html_url: "https://github.com/eblueman/SMS-Center", description: null, default_branch: "main", stargazers_count: 2, forks_count: 1, updated_at: "2026-12-03T00:00:00Z", pushed_at: "2026-12-03T00:00:00Z" };
    }
    return new Response(JSON.stringify(payload), { status: 200, headers: { "content-type": "application/json" } });
  };
  try {
    const response = await worker.fetch(new Request("https://dashboard.test/api/dashboard"), {}, { waitUntil() {} });
    const data = await response.json();
    assert.equal(response.status, 200);
    assert.equal(data.summary.openIssues, 1);
    assert.equal(data.summary.openPullRequests, 1);
    assert.equal(data.summary.latestCi.name, "Android CI");
    assert.equal(data.summary.latestCi.conclusion, "failure");
    assert.equal(data.issues[0].number, 7);
    assert.equal(data.pullRequests[0].draft, true);
    assert.equal(calls.length, 4);
    assert.ok(calls.every((url) => url.startsWith("https://api.github.com/repos/eblueman/SMS-Center")));
  } finally {
    globalThis.fetch = originalFetch;
    if (originalCaches === undefined) delete globalThis.caches;
    else globalThis.caches = originalCaches;
  }
});
