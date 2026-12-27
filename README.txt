Priyamx Blocker (FocusGuard) for Android 2.6 - blocks adult sites, bad words and chosen apps
============================================================

For Android 10 or newer (made for the realme P4x). Free. No account.
It only works on Android, not iPhone.


INSTALL
-------
1. Copy FocusGuard.apk to the phone (USB cable, Google Drive or Telegram to yourself).
2. Tap the file. If Android asks, allow "Install unknown apps" for that app.
3. If Play Protect warns you, tap "More details" > "Install anyway". If it blocks the
   app (it asks for Accessibility), turn off Play Protect: Play Store > your picture >
   Play Protect > gear > turn off "Scan apps with Play Protect". Then install.
   New versions are always updates: tap the file, then Update. Your lock stays.
4. Open FocusGuard.


START
-----
1. Choose how long to lock: 24 hours, 30, 90 or 365 days.
2. Choose the level (Blocking tab). The app lists what each one blocks and doesn't block.
   - Normal: no Accessibility, for phones where Google Pay or a bank app complains about it. Weaker.
   - Strict: with the Screen guard (Accessibility). Blocks the most.
   Then choose the site filter: Standard (adult sites) or Stronger (also proxy sites and mixed
   sites, and safe search).
3. Optional: type extra sites and extra words, and choose apps to block.
   Optional: a friend types a secret PIN. With it, your friend can turn it off early.
4. Tap "Start lock" and read the warning.
5. Allow the VPN request. (It's a filter on your phone. Your normal internet does not
   go through it. Only website names do.)
6. Allow "Uninstall lock" (device admin).

If a switch is grey and won't turn on: Settings > Apps > FocusGuard > the three dots
(top right) > "Allow restricted settings". Then try again.


THE SCREEN
----------
Three tabs at the bottom: Blocking (your lock and switches), Blocklist (sites, words,
apps), Settings (owner mode, version, feedback, test info). Swipe left or right to change the tab.

AFTER START: TURN ON EVERY SWITCH UNDER "PROTECTION"
---------------------------------------------
Order: Battery first, then Uninstall lock, then Owner mode, then Screen guard LAST.
After Screen guard is on, every Settings page that shows "FocusGuard" is covered by
a "Sorry, this page is blocked" screen with one Close button (like BlockerHero).
- Owner mode (strongest, needs a computer once): tap "How" in the app and follow the
  6 steps. One command on the laptop:
    adb shell dpm set-device-owner app.priyamx.blocker/app.focusguard.phone.AdminReceiver
  With owner mode, during a lock Android itself blocks: Safe Mode, uninstalling,
  force stop / clear storage, USB debugging, VPN and Private DNS changes, new users,
  App Clone and changing the clock. Only a factory reset removes it.
- Screen guard (Accessibility): Settings > Accessibility > Installed apps > FocusGuard >
  turn ON. If it's grey: Settings > Apps > FocusGuard > three dots > "Allow restricted
  settings", then try again.
- Always-on VPN: tap Open, tap the gear next to FocusGuard, turn ON "Always-on VPN".
  Leave "Block connections without VPN" OFF. If it's on, your internet stops.
- Private DNS: must be "Automatic".
- Notifications: allow.
- Battery: allow. On realme also: Settings > Apps > FocusGuard > Battery >
  allow background activity and auto launch.
- If you block apps: allow "Usage access" and "Display over other apps".


WHAT IT DOES
------------
- Every website name any app looks up goes to FocusGuard first. Adult sites (77,000
  names, updated every day), your extra sites, and "secret DNS" services get a fake
  answer, so they don't open.
- Every other name is asked to CleanBrowsing, a filter that blocks adult sites too.
  If it doesn't answer, Cloudflare for Families is used.
- Public DNS servers (Google 8.8.8.8, Cloudflare 1.1.1.1 and others) are cut off, so
  apps can't go around the filter.
- Blocked apps: when one opens, a "This app is blocked" screen covers it.
- Schedule: block YouTube (site and app) or other sites only at times you choose, like
  17:00-19:00. It uses the phone's clock and works only during a lock.
- Payment trouble during a lock: on Strict, tap "Payment trouble? Go down to Normal". It changes
  at once for 24 hours (or the hours you set before the lock). Then the app reminds you to turn the
  Screen guard on again. Android doesn't let an app do that by itself, not even in owner mode.
- Blocked words on Normal: only website names are checked, not what you type.
- Blocked words on Strict: adult words (more with the stronger site filter) and your own words. If one is in a
  browser's address bar or typed in any search box, the page closes and FocusGuard's
  screen shows. Whole words only ("Sussex" is fine).
- Settings, the phone app, the home screen and emergency apps can never be blocked.
- Lock screens: during the lock, any page that would turn FocusGuard off (its app info,
  uninstall, the uninstall lock, Accessibility, the VPN page once Always-on VPN is on,
  Usage access, Display over other apps) gets covered by a "FocusGuard is locked" screen. Its only button is Close, which goes
  to the home screen. These screens stop when the lock ends.


MAKING IT STRONGER
------------------
You can add more time, turn on the stronger site filter, go up to Strict, and add sites, words, apps and scheduled times. Removing a
site, word or app takes 24 hours. A scheduled time can't be removed during a lock.


TURNING IT OFF
--------------
- When the time is over, the lock turns off by itself.
- Earlier, way 1: tap "Ask to turn off", wait 24 hours, then tap "Turn off now" within the next
  24 hours. You can cancel the wait. If you don't confirm in time, the request ends.
  It checks the real time on the internet. Changing the phone's clock does not help.
- Earlier, way 2: tap "Type 150 characters to turn off". Ten lines of 15 mixed characters, typed
  by hand (pasting doesn't work). A wrong line is typed again. It works without internet.
- Unlock code from support: Settings > App > Feedback (only during a lock).
- Friend PIN (if you set one): "Turn off early with friend's PIN". 5 wrong tries: wait
  1 hour.
- The app stays. To remove it: Settings > App > Uninstall app, when no lock is on.


TEST VERSION
------------
While testing, every update ENDS the running lock, so you can test each new version.
The final version will not do this.


HONEST LIMITS (read this)
-------------------------
WITH owner mode: the ways out are the ones under "Turning it off", or a factory reset (it erases the whole phone).
Nothing is unbreakable: a factory reset from the recovery menu always works.

ON NORMAL it is easier to get around: turning off Usage access, Display over other apps or the VPN in
Settings is not always covered. Shorts, Instagram Reels and typed words are not blocked.

WITHOUT owner mode it is a speed bump, not a prison:
- Safe Mode (hold the power-off button) turns FocusGuard and its lock screens off. In
  Safe Mode you can turn off the uninstall lock and uninstall it.
- The lock screens check the page about 4 times a second. A very fast tap might get
  through. They need "Usage access" and "Display over other apps".
- realme may name its pages differently. If a page isn't covered, look at "Test info"
  in the app and tell the builder the page name.
- Another VPN app takes FocusGuard's place (only one VPN can run at a time). The app
  then shows "Protection is OFF".
- Private DNS set to a server that isn't on the cut-off list skips the block list.
  The app warns you.
- Force stop or "Clear storage" in Settings may work on some phones (not with owner mode).
- A browser's own "secure DNS" set to a custom provider can skip the filter.
- If both filter servers don't answer, sites stop opening until they answer again.
- A factory reset removes everything.
- Other user profiles, "App clone" / dual apps, and Private Space may not be covered
  (owner mode blocks new users and App Clone; the clone pages are covered too).
- Owner mode can't be set if the phone has accounts or a clone space at that moment.
- Blocked apps: if "Usage access" or "Display over other apps" is turned off, apps
  aren't blocked. The app shows this as a red line. Apps are only blocked while the
  filter is on. A blocked app may show for about a second, and its sound may keep
  playing behind the "blocked" screen.
- Word blocking only reads the address bar and what you type, not every word on a page.
  It needs the Screen guard (Accessibility) switch on.
- It doesn't block pictures inside apps that don't use separate website names
  (some social media).


FILES
-----
FocusGuard.apk   the app
README.txt       this file
