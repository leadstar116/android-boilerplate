# Prioritized gaps and phased roadmap

This is a proposal for review. Phase 1 stopped at audit; no application improvement has begun. Keep Java, minSdk 24, standalone APK, Node 20/Express/SQLite, Android SQLite, Glide and Repository–Model–View unless the owner approves a change.

## Prioritized gap list

| Priority | Gap | Done when |
|---|---|---|
| P0 | No P0 defect proven by current evidence. | Reclassify if device/build testing reveals a release blocker. |
| P1 | Android Gradle build, APK and API 24 runtime unverified | JDK 17/SDK 35 environment builds/tests; direct APK install and all core flows pass on API 24. |
| P1 | Category sync accepts unverified content hashes | Client recomputes record and snapshot hashes, rejects malformed/inconsistent snapshots, preserves cache; instrumented rollback tests pass. |
| P1 | Visual design below requested quality, no screenshots/accessibility proof | Design system and mockups approved; every screen reviewed on device with contrast/font/size/orientation evidence. |
| P1 | Remote-config compatibility/rollback not operationally robust | Compatible version serving, atomic publication, retained revisions, last two local valid manifests, fault tests. |
| P1 | SQLite upgrades throw; release API placeholder | Tested migration chain and build-time production endpoint validation. |
| P1 | Image versioning and real image performance unknown | Versioned URLs and representative image memory/scroll measurements. |
| P1 | Auth abuse controls are single-process; TLS/device crypto unverified | Shared/staged controls and end-to-end HTTPS/token tests. |
| P2 | Search scale, slow-network, cancellation and state restoration | Query plans/load tests, fault-injection tests, saved catalog state. |
| P2 | Screen growth would duplicate UI/request logic | Shared native components and state shells validated by adding several screens. |

## Phases

1. **Verification foundation.** Install a supported JDK 17 and Android SDK 35/Build Tools 35, run Gradle assemble/unit tests, inspect the generated APK, install on API 24 and a current emulator, and record screenshots and workflow results. Add Android integration tests only for category persistence, account/session, pagination and remote-config behavior that cannot be proven by JVM tests. Deliver a reproducible test record.
2. **Data and security correctness.** Verify category hashes before merge, add transaction/failure tests and migrations; exercise auth expiry/revoke on device, HTTPS deployment, rate limiting behind a proxy, and image URL versioning. Fix any P0/P1 defects found in phase 1.
3. **Design approval.** Develop the proposed application-wide tokens, native component specs, high-fidelity mockups and responsive states for every screen. Review with the owner before implementing the redesign. Include API 24 system bars, TalkBack and font scaling.
4. **Reusable UI implementation.** Build shared app bar, search/filter, product tile, image, form, state panel and remote components. Apply them consistently to catalog, detail, auth, settings and Explore. Preserve working behavior and add visual/device checks.
5. **Remote update hardening.** Add schema/capability negotiation, versioned manifests, atomic server publication, rollback history, safe action registry and local last-two-good storage. Demonstrate a new logical screen without replacing the installed APK, plus invalid/offline/older-client cases.
6. **Performance and scale.** Profile startup, scrolling, image heap, 10k/100k product search/paging, server event-loop delay and 50/100-screen maintenance. Address measured bottlenecks and define release budgets.

**Release gate:** a signed APK built against the intended HTTPS API, installed and exercised on API 24 and current Android, with documented functional/security/performance/accessibility results. Source inspection and backend tests alone do not satisfy this gate.
