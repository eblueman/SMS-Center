# SMS Center public project dashboard

A read-only Cloudflare Worker dashboard for the public `eblueman/SMS-Center` repository.

## Runtime
- Worker name: `sms-center-dashboard`
- Public URL: `https://sms-center-dashboard.eblueman.workers.dev`
- Data source: GitHub REST API (public repository endpoints only)
- Refresh: browser refresh every 60 seconds; Worker edge cache for 60 seconds
- No GitHub token, write scope, database, cookies, or user tracking is required.

## Dashboard sections
- Overall project progress and the eight roadmap stages from `PROJECT_KNOWLEDGE_BASE_FA.md`
- Open issues and pull requests
- Latest Android CI status and recent GitHub Actions runs
- Direct links to the relevant GitHub issues and active pull requests

## Progress calculation
- Each roadmap stage is mapped to its relevant GitHub issue numbers and active pull request numbers.
- A stage's checklist percentage is calculated from checked Markdown task boxes in the mapped issues: checked boxes divided by all checklist boxes.
- Overall progress is the simple arithmetic mean of the eight stage percentages. Stages without tracked acceptance checklists currently contribute 0%, rather than being silently omitted from the denominator.
- Open or draft pull requests indicate active work only. They do not count as accepted or completed criteria.
- The API also returns the total checked/available checklist item counts, stage status, linked issues and active pull requests.
- This is a conservative, traceable planning indicator, not a claim that the same percentage of the finished product is production-ready. Missing acceptance criteria should be added to GitHub before their stage can show measurable progress.

## Endpoints
- `/` — Persian RTL dashboard
- `/api/dashboard` — minimal public project summary and roadmap JSON
- `/health` — health check

## Deploy
Upload `worker.js` as an ES module Worker with compatibility date `2026-12-05`, enable the workers.dev subdomain, and enable Worker observability. This repository remains the source of truth; deployments should be traceable to a reviewed commit/PR.

## Security notes
The dashboard is intentionally public and read-only. It returns only public repository metadata, open issues, open pull requests, roadmap checklist summaries, and recent workflow run summaries. It never proxies arbitrary GitHub URLs and accepts only GET/HEAD. GitHub API responses are edge-cached to reduce rate-limit pressure. No secrets or credentials are embedded in the source.
