# SMS Center public project dashboard

A read-only Cloudflare Worker dashboard for the public `eblueman/SMS-Center` repository.

## Runtime
- Worker name: `sms-center-dashboard`
- Public URL: `https://sms-center-dashboard.eblueman.workers.dev`
- Data source: GitHub REST API (public repository endpoints only)
- Refresh: browser refresh every 60 seconds; Worker edge cache for 60 seconds
- No GitHub token, write scope, database, cookies, or user tracking is required.

## Endpoints
- `/` — Persian RTL dashboard
- `/api/dashboard` — minimal public project summary JSON
- `/health` — health check

## Deploy
Upload `worker.js` as an ES module Worker with compatibility date `2026-12-05`, enable the workers.dev subdomain, and enable Worker observability. This repository remains the source of truth; deployments should be traceable to a reviewed commit/PR.

## Security notes
The dashboard is intentionally public and read-only. It returns only public repository metadata, open issues, open pull requests, and recent workflow run summaries. It never proxies arbitrary GitHub URLs and accepts only GET/HEAD. GitHub API responses are edge-cached to reduce rate-limit pressure. No secrets or credentials are embedded in the source.
