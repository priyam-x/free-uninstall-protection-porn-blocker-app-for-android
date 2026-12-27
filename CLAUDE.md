# FocusGuard Phone - handoff

**Owner's big goal (11 Dec 2026):** within one year, a profitable one-person digital product /
service business. Every piece of work should serve that goal. The blocker (Priyamx Blocker,
phone + PC) is the first product; brand: Priyamx (priyamx.com, black/orange). Plan for Play:
`FocusGuardPhone/docs/play-store-plan.md` (free app + Premium subscription).

Android app for the same owner as the PC app (see ../FocusGuard/CLAUDE.md for who he is and
how to talk to him: very short, plain English). Built 10 Dec 2026 in Linux. **Never run on a
phone yet.** No emulator was available (no KVM).

- Spec: `docs/superpowers/specs/2026-11-28-focusguard-phone-design.md` (+ 10 Dec addendum).
- Plan: `docs/superpowers/plans/2026-12-10-focusguard-phone.md`.
- Build: `gradle --no-daemon --max-workers=2 testDebugUnitTest assembleRelease`
  (SDK at ~/android-sdk, `local.properties`). `core/` is plain Kotlin with JVM tests.
- Release key: `signing/` (NOT in git: this repo is public. The owner keeps a private copy; put it
  back in `signing/` before `assembleRelease`, or updates won't install over the old app).

How it works: DNS-only VpnService (DNS 10.111.0.1 / fd00:6f:6f::1, plus public resolver IPs
routed in and dropped, `core/Resolvers.kt`), the app itself excluded. Blocked names get
0.0.0.0 / ::; the rest go to CleanBrowsing DoH, then Cloudflare Family DoH (no plain UDP).
Lock rules in `core/Lock.kt` mirror the PC. Apps: UsageStats poll every 1 s + BlockedActivity.
Foreground type `specialUse` (not systemExempted: that one has runtime conditions).

Lock screens (`core/Protect.kt`, like BlockerHero but without Accessibility): during a lock,
the watcher reads the resumed activity's class from UsageEvents and covers DeviceAdminAdd
(only when the admin is active), VPN pages (only once Always-on is set, never with lockdown),
Usage access / overlay pages (only once granted), and the uninstaller (only when the admin is
off). Polls 0.25 s while Settings is open. Uses internet time carried by elapsedRealtime
(`TrustedClock`); unknown time = keep covering. realme class names are unchecked: the screen
shows the last 15 pages under "Test info". Escape hatch: Safe Mode.

1.2 (versionCode 3) adds an AccessibilityService (`GuardAccessibility`; he turns Play Protect
off to install it): instant covers via `Protect.dangerScreen` (page text contains "FocusGuard"
plus a danger word; never the device-admin activation page), blocked apps on window change,
words (`core/Words.kt`, PC lists) in browser URL bars and typed text, BACK+HOME then cover.
Friend PIN (`core/FriendPin.kt`, salted SHA-256 x20k, set only at Start lock: adding one later
would weaken the lock). Black/orange theme in `Theme.kt` + `res/values/styles.xml`.

Testing on his real phone is safe WITHOUT owner mode (Safe Mode exit). With owner mode only a factory reset exits: test owner mode with a 1-day lock first.
First test: a 1-day lock; check a known adult site in Chrome and another browser; Always-on
VPN; Disconnect in VPN settings (should come back in ~3 s); reboot; block one app.

Not done / deferred (from the final review): the reader thread may stay blocked after the
tunnel closes (one leaked thread per stop); the watchdog's background start may be refused
by Android 12+ (it then shows "Protection is OFF"); a START_STICKY restart can't always go
foreground.

1.3 (versionCode 4): his rule is "no emergency exit while the timer runs, only factory reset".
Only device owner can do that: `Owner.kt` (set once by `adb shell dpm set-device-owner
app.focusguard.phone/.AdminReceiver`) adds `core/OwnerRules` restrictions (no_safe_boot,
no_control_apps, no_debugging_features, VPN/Private DNS/date config, users, clone profile),
blocks uninstall and sets always-on VPN (lockdown off) while a lock file exists; `release()`
on removal. Factory reset is left allowed on purpose. `dangerScreen` is now BlockerHero-strict:
any Settings page mentioning FocusGuard is covered, except setup pages not done yet (VPN,
usage, overlay, battery, notifications); app info always; clone pages and (once owner) USB
debugging pages always; Phone Clone app covered. "Sorry" screen with reason + Close at bottom.
Owner mode is untested on realme.

1.4 (versionCode 5): any time from 1 minute to 365 days (number + minutes/hours/days), for
the date lock, the delay, and "Make it stronger". `LockState.delayMinutes` (was hours); the
file writes `delaymin=` and still reads old `delay=` hours. `Texts.toMinutes` / `Texts.duration`.

1.5 (versionCode 6): renamed on screen to "Priyamx Blocker" (package stays app.focusguard.phone;
`Protect` matches both names). New UI like BlockerHero but square boxes, black/orange: top bar,
bottom tabs Blocking / Blocklist / Settings, orange section tabs, switch rows with (i) info.
Features seen in BlockerHero but not built: `docs/later-features.md`.

1.6 (versionCode 7): fixes (1) the app covering itself: Accessibility judged the event's package
but read `rootInActiveWindow` (our own screen, full of "Priyamx Blocker" + "Turn off"); now
`core/Screen.judge` uses the active window's package and skips our own; (2) unselected apps
covered by late/background events: blocked apps are covered only when on screen.
**TESTING SWITCH:** `core/TestReset.ON = true` ends the lock on every update (his request, to
test each version). It is a way out of the lock: set it to false for the final build.

1.7 (versionCode 8): the real reason 1.6 "didn't work": `dangerScreen`'s catch-all covered the
package installer's UPDATE page (it shows the app name), so no update could be installed during
a lock. Installers now only count for uninstall words. He must install 1.7 from Safe Mode (1.5
blocks the installer). Test version only: blocked apps can be removed with the X during a lock.

2.0 (versionCode 9): his choice, the app ID is now `app.priyamx.blocker` (for Google Play; it can
never change again). Only `applicationId` changed; the code package / namespace stays
`app.focusguard.phone`, so components are `app.priyamx.blocker/app.focusguard.phone.X`
(the owner-mode adb command uses the full class name). One fresh install on his phone.

2.1 (versionCode 10): his choices. Logo B4 (two-tone orange shield, black serif "PX", vector in
`ic_launcher_fg/bg`, one-colour `ic_shield` for notifications). One lock type on screen: 24 h /
30 / 90 / 365 days (`Lock.PRESETS`), no early exit (his rule); it ends by itself (`Ending.check`,
internet time, from app open and the 15-min watchdog) with a "Renew?" notification. Blocklist
delete during a lock waits 24 h (`LockState.removals`, `Lock.requestRemoval/applyRemovals`,
cancelable); main switches still can't be turned off. Sorry page: logo + live countdown.
Settings: Protection / App (Version + What's new) / Developer (Reset = `Ending.resetAll`, Test
info). Guide only in the top bar. Old delay locks still work (code kept). Feedback button waits
for his support email. Later: 3 protection levels (Normal/Hard/Extreme), unlock code via support.

2.2 (versionCode 11): his phone tests. First-setup checklist on the Blocking tab (7 permissions,
Screen guard last) before Start lock. Protection is "armed" while the uninstall lock (device
admin) is on, even with no lock (`Protect.armed`, his choice 8A): only the app's own pages, by
name in the title zone (first 6 texts) or a remove word; clone/debug escapes only during a lock.
Removal: Settings > App > Uninstall app (releases owner + admin first). Launcher never covered
(any long-press matched our icon's name). Words: any editable box/URL bar checked on every event
and erased (ACTION_SET_TEXT "") before the cover. New app picker (search, one Done, one at a
time). Friend PIN / date end: lock ends (`Ending.end`), no uninstall popup. Removed the blocklist
box and the "Block apps" row from the Blocking tab.

2.3 (versionCode 12): Feedback (Settings > App: subject list, opens email to the support
address in `MainActivity.SUPPORT_EMAIL`). Unlock code from support (`core/UnlockCode`, his
choice: ends the lock right away): random request code "123-456" kept in prefs until used;
answer = HMAC-SHA256(secret, "unlock:123456"), first 4 bytes mod 1e6. 5 wrong: 1-hour wait.
Secret in `signing/unlock.properties` (NOT in git) -> `BuildConfig.UNLOCK_SECRET`; his private
code maker page is `signing/code-maker.html` (same secret, WebCrypto). Lose `signing/` = no
updates and no codes: he keeps a private copy.

2.4 (versionCode 13): Socials (`core/Socials`): YouTube Shorts, Instagram Reels, Facebook Reels,
WhatsApp Status, each chosen (`LockState.socials`, keys yt/ig/fb/wa, file `socials=`; only added during
a lock). GuardAccessibility: view ids, activity class (state change), a selected tab named
Shorts/Reels, or the URL in an address bar -> BACK + Sorry screen (no HOME: the rest of the app works).
Ids must be specific: broad prefixes matched the YouTube home shelf / Instagram tab bar. Tested on his phone 18 Dec: all work.

**Updates, not new apps (his request):** every build he gets must be an update: same app ID
`app.priyamx.blocker` (since 2.0), same key in `signing/`, and a higher `versionCode` each time. An update
keeps his lock and settings. 1 = first build, 2 = lock screens (sent as 1, re-sent as 2).

**How he wants to work (11 Dec 2026):** collect all his ideas first in a list. Build only after
he says go. Then test, review, and give the work an honest score out of 10. No small builds
one by one (they waste tokens). Ideas list: `docs/ideas.md`.
Always discuss and confirm with him first. Never guess or assume what he wants: ask him
questions (short, with A/B choices).

2.5 (versionCode 14): scheduled blocking (`core/Schedule.kt`). A window "HH:MM-HH:MM" (phone time,
may cross midnight) plus sites (default YouTube, youtube.com / youtu.be / youtube-nocookie.com).
Works ONLY while the lock is on (his choice, 23 Dec 2026). The VPN checks the window on each
lookup (`FilterVpnService.scheduledNow`), so no timer is needed. Added in the Blocking tab
("Schedule" section): before a lock two boxes; during a lock only "Add a time or site". Up to 10
windows. Add-only, like every other list. Lock file keys: `schedules=`, `schedulesites=` (old
files have none and still load). Phone-clock time: a user who changes the clock can move a window.
Note: `TestReset.ON` is still true, so installing 2.5 ends a running lock (his test setting).

2.6 (versionCode 16): two ways out of any lock (his choice 27 Dec 2026: "both"): `Lock.startDelay` now
works on date locks too (`EXIT_WAIT_MINUTES`, 24 h by internet time, then 24 h to confirm), and
`core/TypeOut` (10 lines of 15 random characters, a wrong line is retyped, no paste, works offline).
They replace the Reset button and the old "no early exit" rule: the app must never lock him out.
Any new lock feature must keep both working. Swipe between tabs (`core/Swipe`,
`MainActivity.dispatchTouchEvent`; not from text boxes or switches). The setup choices survive a tab
change. Unlock code moved into Feedback (only listed during a lock). Schedule also covers the YouTube
app (`Schedule.blocksApp`): the app doesn't use youtube.com names, so DNS alone missed it. YouTube
Studio's app is not covered. `TestReset.ON` is still true.
Levels (`core/Levels`, `LevelSwitch`, `MainActivity.levelSection`): Normal = `Store.withoutGuard`, no
Accessibility; the watcher in `FilterVpnService` then does apps, the schedule and `Socials.byPageName`
(page names from Usage access, `Social.withoutGuard`), DNS also looks for blocked words in site names
(`Words.inSiteName`), and `BlockedActivity.EXTRA_REOPEN` restarts the app fresh, because nothing can press
Back. Strict = the Screen guard as before. `Levels.RULE` = AT_ONCE: `LevelDrop` lasts `Store.levelHours`
by internet time, then a reminder; no app can turn Accessibility on (device owner neither). A lowered
level never ends the lock. "Strict" for the site filter (`Level.STRICT`) is now called "Stronger site
filter" on screen. Never hide from or trick payment apps. Type-checked against Android 15 classes and
146 JVM tests pass, never run on a phone.
APK without Google's SDK (27 Dec): `linux-only/build.sh` (aapt2, dx, Kotlin from Gradle, android-all jars), then
`linux-only/test.sh` opens the real screens in Robolectric (9 tests: setup, start a lock, both ways out, payment
button, swipe, Feedback, Sorry screen). Signed with a NEW key, because signing/ wasn't found: it can't update the
old app, and `UNLOCK_SECRET` is empty there. Never commit a key. Fixed by those tests: a swipe that starts on a
switch now changes the tab.
Plain-English guide for the owner: `BRAIN.md`. Keep it up to date with every change.
