# Priyamx Blocker: the brain file

This file explains the whole phone app in plain English. Give it to any AI, together with the file you
want to change, and say what you want. Version 2.6, 27 December 2026.

## What the app does

It blocks adult sites, your own sites, words and apps, and short videos on an Android phone. You start
a lock for 24 hours, 30, 90 or 365 days. During a lock you can add blocks, but not quietly remove them.

## The levels

- **Normal:** no Accessibility, because Google Pay and bank apps may complain about it. It blocks sites,
  whole apps, scheduled times, WhatsApp Status and Facebook Reels (when they open full screen). It can't
  block YouTube Shorts, Instagram Reels or typed words, and some Settings pages stay open, so it is
  easier to get around.
- **Strict:** the Screen guard (Accessibility) too. Everything works.
- **The "Payment trouble?" button:** during a lock, Strict goes down to Normal at once for 24 hours, or
  the hours set before the lock. Then the app reminds you. You turn Accessibility on by hand, because
  Android doesn't let an app do it.
- A third level, Difficult, is not decided yet.

## The ways out (never remove these)

1. The time ends: the lock turns off by itself.
2. Ask to turn off: wait 24 hours, then confirm within the next 24 hours. Needs internet.
3. Type 150 mixed characters: ends the lock at once. Works without internet.
4. Friend PIN, if a friend set one.
5. Unlock code from support: Settings > App > Feedback.
6. Safe Mode, if owner mode is off. A factory reset always works, but erases the phone.

## Where each part is

All paths start at `app/src/main/java/app/focusguard/phone/`.

| Part | File |
|---|---|
| The screens, buttons and texts | `MainActivity.kt` |
| Colours and button style | `Theme.kt` |
| The "Sorry" screen | `BlockedActivity.kt` |
| The site filter, and covering blocked apps | `FilterVpnService.kt` |
| Reading the screen for words, Shorts and Reels | `GuardAccessibility.kt` |
| The lock rules: time, 24-hour request, removing items | `core/Lock.kt` |
| The typing challenge: how many lines, how long, which characters | `core/TypeOut.kt` |
| The schedule: times, YouTube site and app | `core/Schedule.kt` |
| Shorts, Reels and WhatsApp Status | `core/Socials.kt` |
| Blocked words | `core/Words.kt` |
| The levels: what the screen says, hours, the button's rule | `core/Levels.kt` |
| Going down and up between levels | `LevelSwitch.kt`, and `levelSection` in `MainActivity.kt` |
| Swipe between tabs | `core/Swipe.kt` |
| Which Settings pages are covered | `core/Protect.kt` |
| Owner mode limits | `core/OwnerRules.kt`, `Owner.kt` |
| Saving the lock on the phone | `Store.kt`, `core/StateText.kt` |
| The adult site list (76,814 names) | `app/src/main/assets/blocklist.txt` |
| Version number | `app/build.gradle.kts` |
| Checks that the rules still work | `app/src/test/` |
| Building and opening the screens on a computer without Android Studio | `linux-only/` |

## What has access to what

- **VPN:** sees website names only, not pages. It is a filter on the phone. Names that are not blocked
  are asked at CleanBrowsing, or Cloudflare for Families if that doesn't answer.
- **Accessibility (Screen guard, Strict level only):** reads the screen to find blocked words, short videos and pages that
  would turn the app off. Nothing it reads leaves the phone.
- **Usage access:** sees which app is open. **Display over other apps:** shows the "Sorry" screen.
- **Device admin (Uninstall lock):** makes Android refuse to uninstall the app.
- **Internet:** the filter servers, the real time, and the daily site list. No account, no server of ours.

## Safe changes to try first

- A text or label: `MainActivity.kt`. A colour: `Theme.kt`.
- A longer or shorter typing challenge: `LINES` and `LINE_LENGTH` in `core/TypeOut.kt`. Also change the
  "150" in the texts of `MainActivity.kt` and in `TypeOutTest.kt`.
- The default sites of the schedule: `DEFAULT_SITES` in `core/Schedule.kt`.

## Rules for every change

1. Keep both ways out (24-hour request and typing) working.
2. Make the version number (`versionCode`) higher every time.
3. If you change what a level can do, change its list in `core/Levels.kt` too. The app shows that list.
   Never hide the app from payment apps or trick their check.
4. Never change the app ID `app.priyamx.blocker`. It would become a different app.
5. Run the tests: `gradle testDebugUnitTest`.
6. Build: `gradle assembleRelease`. It needs the private `signing` folder. Without it, the new file won't
   install over your app.
7. Never put the `signing` folder, a password or a key on GitHub or in a chat. This repository is public.

## The signing key, and the "NEW-KEY" install file

A signing key is like a seal. The phone accepts an update only when the seal is the same as before.

- **Original key:** in the `signing` folder of the old app. A file made with it installs over the old app and keeps
  everything.
- **New key (27 December 2026):** the file `PMX-Mobile-Blocker-2.6-NEW-KEY.apk` uses it, because the original
  folder couldn't be found. It can't install over the old app. The old app has to be removed first, when no
  lock is running, and the lists and permissions are set up again.
- After that, every later update needs the new key. If it is lost, the same thing happens again.
- In the NEW-KEY file, "Unlock code from support" only says that codes aren't available. Codes need a secret
  from the original folder. The other ways out don't need it.

## Still a test version

`core/TestReset.kt` has `ON = true`: installing an update ends the running lock. Before you give the app
to other people, make it `false`.
