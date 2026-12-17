# FocusGuard Phone - design

Date: 28 Nov 2026. Status: reviewed by a builder; waiting for the owner's approval.

## Intent and why

The owner built FocusGuard for Windows (`../FocusGuard/`): a self-control tool he chose for
himself that blocks adult websites until a date he picks, and makes removing it before then
slow and annoying. He wants the same thing on his phone, a **realme P4x** (Android 15,
realme UI 6.0, MediaTek Dimensity 7400 Ultra; may get Android 16).

He is not a developer. He was offered two ways:

- **A. Strong lock:** one-time USB setup from his PC that makes the app the phone's
  "device owner" (needs signing out of Google/realme accounts for a few minutes).
- **B. Easy setup:** just install the app on the phone. No PC, no cable.

He was told plainly that B "is easy to break: you could delete it in about a minute", and
**he picked B**. So this app is a real filter plus speed bumps, not a lock. It must never
claim to be unbreakable.

## Goals

1. **Real filtering in every app and browser** on the phone:
   - the same block list as the PC app (StevenBlack/hosts "porn-only", ~77k domains),
     bundled in the APK and refreshed daily from the same URL
     (`https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn-only/hosts`,
     reject a download with fewer than 20,000 entries);
   - extra sites he types in (blocked with every subdomain);
   - known DNS-over-HTTPS / DNS-over-TLS / Tor hostnames (the PC app's `BypassHosts` list);
   - everything else answered by CleanBrowsing (Standard = Adult filter, Strict = Family
     filter), falling back to Cloudflare for Families if CleanBrowsing doesn't answer.
2. **Same lock rules as the PC app:** lock for 1-365 days; the lock can only be made longer
   or stricter (Standard -> Strict, more sites), never shorter or weaker; an extension is
   capped at now + 366 days; removal works only after the date, checked against **internet
   time** (HTTPS `Date` headers), not the phone clock.
3. **Speed bumps** that make switching it off take effort:
   - device admin: while active, Android won't uninstall, force stop or clear the app's
     data until it's deactivated first;
   - the filter turns itself back on if it's switched off, and starts again after a reboot;
   - guided setup of Android's "Always-on VPN" (but **not** "Block connections without
     VPN", see Speed bumps);
   - guided setup of realme's battery / auto-launch settings so the phone doesn't kill it;
   - a loud, persistent notification whenever protection is off.
4. **One simple screen**, like the PC control panel, in very plain English (the owner
   finds technical wording hard to follow).
5. **Install without a PC:** he downloads the APK on the phone and taps it.

## Non-goals

- Device owner / USB setup (approach A). It may come later as a separate project.
- iPhone. Play Store listing. Blocking whole apps. Rooting.
- An Accessibility-service "watchdog" that kicks you out of Settings screens (see Constraints:
  Play Protect in India blocks sideloaded apps that declare one).
- Sync with the PC app. Accounts, servers, analytics.

## Anti-goals (a failure even if it technically works)

- Saying or implying it can't be removed. The README keeps an honest-limits section, like
  the PC app's.
- Looking or acting like malware: no tricks such as locking the screen when someone tries to
  deactivate device admin, no hidden icon, no permissions it doesn't need.
- Breaking the phone's internet because of a bug in the filter (see Failure behaviour).
- Noticeable battery drain or slow browsing.
- Sending anything about the owner anywhere. The only network calls are: DNS upstream
  queries, the daily block-list download, and the internet-time check.

## Constraints

- **Phone:** realme UI kills background apps aggressively. Plan for the service being
  killed and restarted; don't rely on long-running timers alone.
- **One VPN at a time on Android.** The filter uses Android's VPN slot, so he can't use
  another VPN app while it's on. That's also a feature: starting another VPN app switches
  the filter off, which the app must detect and nag about.
- **Play Protect "enhanced fraud protection" (India pilot since Oct 2024)** blocks installing
  sideloaded apps (from browsers, messaging apps, file managers) that declare Accessibility,
  notification-listener or SMS permissions. The app must declare none of these.
- **Android 13+ "restricted settings"** may grey out some permissions for sideloaded apps
  until the user taps App info > three-dot menu > "Allow restricted settings". If device
  admin activation is affected on Android 15 / realme UI, the setup screen must explain
  that step.
- **Google developer verification** for sideloaded apps starts in other countries from
  Sept 2026, globally in 2027. Sideloading works today; later, installs may need Google's
  "advanced flow" or ADB. Out of scope now; mention it in the README.
- **Build environment:** this cloud workspace can't reach `dl.google.com` (Android SDK and
  Google Maven) right now; the owner has to approve adding it. Maven Central, the Gradle
  plugin portal and `services.gradle.org` are reachable. Running downloaded tool binaries
  was refused once by the workspace's permission check, so the owner may need to allow it.
- **Owner's skills:** every step he does must be one small action with exact words to tap.

## Approaches considered

| | What it is | Trade-off |
|---|---|---|
| **A. Strong lock (device owner)** | One-time USB/ADB setup from his PC. App can block its own uninstall, force Private DNS, block VPN apps, Safe Mode and Settings factory reset. | Strongest (only a full wipe gets out early), but a fiddly setup; realme/ColorOS sometimes refuses device-owner setup unless the app is signed with the public AOSP test key; a bug is also stuck until the date. |
| **B. Easy setup (picked)** | Normal app: local VPN DNS filter + device admin + self-restart + guided Android/realme settings. | Installs in minutes with no PC, but someone determined can deactivate device admin and uninstall it in about a minute, or boot into Safe Mode. |
| C. No app | He sets Private DNS to CleanBrowsing himself. | Real filtering, zero lock. |

**He picked B** because he doesn't want the PC/cable setup. A remains the upgrade path.

## Design

### Filter (DNS-only local VPN)

- A `VpnService` that captures **only DNS**: it sets a virtual DNS server (IPv4 and IPv6,
  inside private ranges) and routes only those addresses into the tunnel. Normal traffic
  doesn't go through the app, so speed and battery are unaffected.
- The app's own traffic is excluded from the VPN (`addDisallowedApplication(self)`), so its
  upstream queries, block-list download and time check go out directly.
- For each query: if the name (or any parent domain) is on the block list, the extra sites,
  or the bypass list, answer `0.0.0.0` / `::` for A/AAAA (and an empty answer for other
  types). Otherwise forward to the upstream and relay the answer.
- **Upstream:** CleanBrowsing over **DNS-over-HTTPS** as primary
  (`https://doh.cleanbrowsing.org/doh/adult-filter/` for Standard,
  `.../doh/family-filter/` for Strict), because some Indian mobile networks intercept plain
  port-53 DNS, which would silently skip the filter. Fallback when CleanBrowsing fails:
  Cloudflare for Families DoH (`https://family.cloudflare-dns.com/dns-query`). Builder may
  add plain-UDP CleanBrowsing as a last resort.
- **Bypass closing:** also route the IPs of well-known public resolvers (Google, Cloudflare
  1.1.1.1/1.0.0.1, Quad9, OpenDNS, AdGuard, NextDNS, ControlD, Mullvad, CleanBrowsing's
  unfiltered ones if any, both IPv4 and IPv6) into the tunnel and **drop** that traffic.
  That stops apps or browsers that hardcode those resolvers, DoH/DoT to them, and Android's
  Private DNS set to one of them (the phone then shows "Private DNS server can't be accessed"
  until it's set back to Automatic). Keep the list in one place in code.
- Matching: exact name or any parent domain. The list is held in memory in a compact form
  (77k names); lookups must be fast enough that DNS answers add no noticeable delay.

### Lock and state

- State: unlock time (UTC), level (Standard/Strict), extra sites, install time, last
  block-list update. Stored in the app's private storage.
- Rules (same as PC): extend only, capped at now + 366 days; Standard -> Strict only; sites
  only added. The UI never offers stop, pause or shorten.
- **Internet time:** HEAD requests to google.com, microsoft.com, cloudflare.com, github.com;
  take the first valid `Date` header (year >= 2024). Used only for removal.

### Speed bumps

- **Device admin** (`DeviceAdminReceiver` with no policies, or the minimum needed). Activated
  as part of "Start lock". `onDisableRequested` returns: "FocusGuard is locked until
  <date>. You set this up for a reason." If it gets deactivated during the lock: persistent
  notification, and the app asks to re-enable it every time it's opened.
- **Self-restart:** on `onRevoke`, at boot, after app update, and from a periodic check
  (WorkManager or alarms; builder's call), restart the VPN if `VpnService.prepare()` returns
  null. If it doesn't (another VPN app took the slot, or consent was revoked), post a
  high-priority notification "Protection is OFF - tap to turn it back on".
- **Guided Android settings:** show whether Always-on VPN is on (`VpnService.isAlwaysOn()`,
  API 29+), with a button that opens VPN settings and one-line instructions.
  *(Builder-check call)* Do **not** guide him to "Block connections without VPN": with a
  DNS-only tunnel it would block all normal traffic and take the phone offline. If the app
  sees it on (`isLockdownEnabled()`), show how to turn it off. Builder confirms this on the
  phone; a full tunnel (all traffic through the app) was considered and rejected: it needs
  much more code (likely native) and risks the battery and speed anti-goals.
- **Private DNS gap** *(builder-check call)*: Android's Private DNS set to a provider that
  isn't on the drop list, or to CleanBrowsing directly, sends DNS around the tunnel and
  skips the block list. The app detects it (`LinkProperties.getPrivateDnsServerName()` /
  `isPrivateDnsActive()` on the active network), shows "Private DNS: changed - [Fix this]"
  on the screen and posts the same persistent notification as when the filter is off.
  "Automatic" mode is fine (the tunnel answers it on port 53). Listed in honest limits.
- Over-broad extra sites *(builder's call)*: refuse public suffixes like `co.in` or `com`.
- **Guided realme settings:** ask to ignore battery optimisation; explain realme's
  "Allow background activity" / "Auto launch" with exact taps (deep links where they exist,
  plain instructions where they don't).
- Builder should check on Android 15 whether an active device admin really disables Force
  stop and Clear storage in realme UI; if not, say so honestly in the README.

### Removal (only after the date)

- "Remove FocusGuard" is enabled only once the phone clock says the date has passed. Pressing
  it checks internet time. If internet time is past the date: stop the VPN, deactivate
  device admin, and open Android's uninstall prompt. Otherwise show "Still locked until
  <date>". No internet: "Connect to the internet and try again."

### Failure behaviour

- If both upstreams fail, keep blocking listed names but let other queries fail
  (no internet is better than unfiltered internet), and show the problem on the screen.
- If the app crashes, the phone's internet keeps working but unfiltered until the app is
  restarted (Always-on VPN restarts it); the notification says protection is off.

### Screen

One screen, plain words, similar to the PC panel:

```
FocusGuard
LOCKED - 29d 4h left
Until Sun 28 Dec 2026, 2:10 PM

Site filter     ON (77,012 sites + 2 of yours)
Level           Standard
Uninstall lock  ON
Always-on VPN   OFF  [Fix this]
Private DNS     OK
Battery         Not protected  [Fix this]

Add days  [ 0 ]      Level ( ) Standard (o) Strict
Add sites to block: [ reddit.com          ]
[ Apply changes ]   You can make it longer or stricter, never shorter.

[ Remove FocusGuard ]  (only after the date)
```

Before the first lock: the same screen with "Lock for [30] days", level, optional sites and
a "Start lock" button with a clear confirmation ("You will NOT be able to remove it, pause it
or shorten it until <date>").

### Permissions

INTERNET, FOREGROUND_SERVICE (+ the right foreground-service type for a VPN on Android 14+),
RECEIVE_BOOT_COMPLETED, POST_NOTIFICATIONS, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
REQUEST_DELETE_PACKAGES; `BIND_VPN_SERVICE` on the service and `BIND_DEVICE_ADMIN` on the
receiver. Nothing else.

### Honest limits (for the README)

He can remove it in about a minute: Settings > Device admin apps > deactivate, then
uninstall. Setting Private DNS to an unlisted provider skips the block list (the app nags
about it). Safe Mode switches it off while in Safe Mode. Other user profiles, Private Space
and cloned apps may not be covered. A factory reset removes it. It doesn't cover other
devices. The strong version (approach A) closes most of these.

### Testing

- JVM unit tests: DNS packet parsing/building, domain matching (exact + parent), site-name
  cleaning (port the PC app's `ConvertTo-SiteName` cases), lock rules (extend-only, cap,
  stricter-only), `Date` header parsing, block-list parsing and the 20k rule.
- On his real phone: because B is removable, testing on the real phone is safe (unlike the PC
  app). First run: install, start a **1-day** lock, check that a known adult site and
  `nslookup`-style lookups are blocked in Chrome and in another browser, that turning the
  VPN off in Settings comes back within a minute, that reboot keeps it on, and battery use
  after a day.

## Build (builder-check call)

Build in this cloud workspace. Before building, propose adding `dl.google.com` to the
workspace network (the owner approves a pop-up). If running the downloaded build tools is
refused by the permission check, stop and ask the owner; fallback is GitHub Actions if he has
a GitHub account, else Android Studio on his PC with a step-by-step walkthrough. The plain
Kotlin logic (DNS, matching, lock rules) is written as JVM-testable code so its tests run
even before the Android SDK is available.

## Left to the builder

Package name, Kotlin code structure, Views vs Compose (prefer whatever keeps dependencies
small), DoH client implementation, the exact resolver IP list, restart mechanism, minSdk
(29+ is fine; target the latest SDK), signing (generate a release key; it must be kept with
the project so future updates install over the old version - hand it to the owner with the
project files), icon, and README wording (plain, like the PC README).

## Addendum, 10 Dec 2026 - approved by the owner

He approved the design (reply "OK") and added, to match the PC app:

### Time delay (lock type chosen at "Start lock", like the PC)

- "Until a date" (1-365 days) or "Time delay" (24 h / 48 h / 72 h / 7 days).
- Same rules as the PC app: `delayHours` can only go up (cap 168); "Turn off..." starts a
  wait at **internet time**; while waiting, "Cancel request"; after the wait, a 24 h confirm
  window with "Turn off now" (checked again with internet time); after the window the request
  ends. Clearing an expired request uses internet time only (no internet: keep it). The
  screen uses the phone clock corrected by the last internet-time offset.
- In delay mode `unlockUtc` = 2020-01-01 and date extensions are ignored; in date mode the
  delay requests are ignored.
- Removal (both modes) = stop the filter, deactivate device admin, open the uninstall prompt.

### Block apps ("try", his word)

- He picks apps from a list of launchable apps on the phone (no typing).
- Detection: the filter's foreground service polls `UsageStatsManager.queryEvents` about once a
  second for the app that came to the front. Needs **Usage access** (Settings > Usage access),
  a special permission the user turns on; not one Play Protect's India pilot blocks.
- Action: open FocusGuard's own "This app is blocked" screen on top, with a "Go to home
  screen" button. Starting a screen from the background needs **Display over other apps**
  (`SYSTEM_ALERT_WINDOW`), which he also turns on in the guided setup.
- Never blockable: FocusGuard itself, Settings, the phone/dialer app, the home-screen app,
  System UI, and the emergency/SOS apps (`com.android.settings`, the default dialer and
  launcher, `com.android.systemui`, packages containing `emergency`/`sos`).
- Apps can only be added while locked, never removed (like sites).
- Honest limits: it works only while the filter service runs; Usage access or "Display over
  other apps" can be turned off in Settings (the screen nags, like Private DNS); the app may
  show for about a second before it's covered.

### Block words: not on the phone

Needs an Accessibility service, which Play Protect's India pilot blocks for apps installed
from outside the Play Store. Left out on purpose.

### Build choices (builder's call)

Package `app.focusguard.phone`, Kotlin, plain Android Views, no third-party libraries.
Pure logic (DNS packets, domain matching, site cleaning, lock and delay rules, block-list
parsing, app safety rules) lives in `core/` with no Android imports and JVM unit tests.
minSdk 29, target/compile SDK 35. Foreground service type `systemExempted` (allowed for
the active VPN app).
