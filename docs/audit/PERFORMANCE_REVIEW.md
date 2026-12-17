# Performance and scalability review

## Measurement boundary

The only fresh timing from this audit is the Node 20 integration suite: 8 tests passed in **6.9 seconds**, including setup and scrypt work. Individual test durations are not reliable endpoint latency benchmarks. No Android SDK/device, profiler, release APK or large test catalog was available; startup time, frame timing, heap, GC, navigation and API 24 responsiveness are **unmeasured**. The 120-row seed is too small to establish thousand-product performance.

| Path | Current behavior | Risk and priority | Measurement/acceptance plan |
|---|---|---|---|
| Startup | `ShopApplication` creates repositories/executor; catalog starts category read and product fetch. | Parallel I/O can contend; no cold-start trace. **P1** | Measure launch to first usable catalog on API 24 low-end and modern device, warm/cold, p50/p95. |
| Activity navigation | New Activity for detail, settings, account and each remote page. | Deep remote navigation grows back stack; recreation may reset scroll. **P2** | Repeated 100-open/close cycle with memory and state checks. |
| RecyclerView | Stable IDs, disabled animator, 20-item pages, 96dp Glide override, skeleton rows. | `notifyDataSetChanged` on reset, fixed-width skeleton, image decode under rapid scroll. **P1** | Frame timing/jank and heap during 120 and 10k-row scroll. |
| Catalog paging | Cursor by product ID, limit 20, adapter set suppresses duplicate IDs. | SQL `LIKE '%term%'` cannot use a normal prefix index; catalog updates can cause omissions. **P1** | Seed 10k/100k rows, `EXPLAIN QUERY PLAN`, p50/p95 search and page latency. |
| Network | 8s connect/10s read timeout; max 2MB response; no retry/backoff. | Slow link can occupy executor threads and leave generic errors. **P1** | Inject 2G-like delay, loss and disconnect; test cancellation and retry latency. |
| Concurrency | 3 core / max 4 threads, queue 32; screen refresh, category sync, auth and products share pool. | Full queue rejects work; `TaskScope` failure callback may run on submission thread; futures may block on network despite interrupt. **P2** | 40 concurrent actions under delay; log queue/rejection and UI responsiveness. |
| SQLite Android | WAL, category transaction; all calls off UI thread via `TaskScope`. | `store.hash()`/`store.list()` are serialized and refresh reads twice; no migration. **P2** | Instrument DB time for 10k categories, transaction rollback and cold cache read. |
| SQLite server | `better-sqlite3` synchronous queries and scrypt async. | A slow query blocks Node event loop; one DB writer limits concurrent writes. **P2** | Load test 100 concurrent clients with 10k/100k products; event-loop delay and p95 latency. |
| Images | Glide memory/disk caching; list thumbnail override; detail/remote original-size target. | Larger image memory and stale URL cache; four demo assets hide real-world decode costs. **P1** | Use representative 1–5MB images, rapid scroll, heap/GC and cache hit rate. |
| Remote pages | Full manifest max 64KB, 30 pages/40 blocks; all page views inflated in ScrollView. | 40 rich blocks can inflate at once; repeated page Activities add overhead. **P2** | Render maximum valid manifest and profile frame/heap on API 24. |

## Required performance gates before scaling claims

Choose explicit budgets with the product owner after baseline measurement. At minimum, record cold/warm startup, first catalog result, p50/p95 API latency for catalog/search/auth/config, dropped frames during rapid scroll, peak heap/GC, query plans at 10k and 100k products, category sync transaction duration and executor queue/rejections. Repeat under slow/unreliable network and after 100 navigation cycles. Make the scripts, device profile, data sizes and raw results reproducible. No 50/100-screen or 100k-product performance claim is supported yet.
