# FocusGuard Phone Implementation Plan

> Executed inline (native), TDD for everything in `core/`.

**Goal:** Android app (realme P4x, Android 15) that filters adult sites in every app with a
DNS-only local VPN, locks by date or time delay, adds speed bumps, and closes chosen apps.

**Spec:** `docs/superpowers/specs/2026-11-28-focusguard-phone-design.md` (incl. the 10 Dec addendum).

## Global Constraints
- Kotlin, plain Android Views, no third-party libraries; minSdk 29, target/compile 35.
- `core/` has no Android imports and JVM unit tests (`gradle testDebugUnitTest`).
- Only network calls: DNS upstream, daily block-list download, internet-time check.
- Permissions only those in the spec + PACKAGE_USAGE_STATS, SYSTEM_ALERT_WINDOW,
  FOREGROUND_SERVICE_SYSTEM_EXEMPTED, QUERY via `<queries>` launcher intent.
- Plain, short English in every on-screen text.

## Review Focus
- A bug must never take the phone offline permanently: only DNS goes through the tunnel.
- Internet time only for removal, starting a wait and clearing an expired wait.
- Never blockable apps (self, Settings, dialer, launcher, System UI, emergency).
- Malformed DNS / IP packets must not crash the filter thread.
- Extra sites: public suffixes and the four time-check sites refused.

## Tasks
1. `core/Domains.kt` + `core/BlockList.kt`: site cleaning, DomainSet (exact + parent), hosts
   parsing with the 20k rule. Tests: PC cases, `co.in`/`com` refused, time sites refused.
2. `core/Dns.kt` + `core/Packets.kt`: DNS query parse, blocked answers (A 0.0.0.0, AAAA ::,
   other types empty), IPv4/IPv6 UDP parse and reply build with checksums. Tests incl. garbage.
3. `core/Lock.kt` + `core/StateText.kt` + `core/HttpDate.kt`: lock rules (date/delay, extend
   only, cap, stricter, add-only lists, delay status/removal/start/cancel/clear by net time),
   state save format, Date header parse. Tests mirror the PC tests.
4. `core/AppRules.kt` + `core/Texts.kt`: never-blockable rules, status texts.
5. Android: Store, NetTime, Upstream (DoH + fallbacks), FilterVpnService (DNS loop, resolver
   drop, app watcher), receivers (admin, boot, update), watchdog job, notifications.
6. Android UI: MainActivity (status rows with Fix buttons, start/apply/turn-off, app picker),
   BlockedActivity; manifest; bundled block list asset; release signing.
7. Build release APK, README (plain + honest limits), zip; final review.
