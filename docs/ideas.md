# Ideas list (build only when he says go)

## Built in 2.1 (12 Dec 2026)
1. New logo: orange and black, uses P or PX. He chose B4 (two-tone orange shield, black PX): 'Priyamx gives protection'.
2. One "Reset" button: everything off, timer 0, blocklist empty, owner mode removed;
   works during a lock. Temporary, only while testing; removed later.
3. Countdown on the Sorry page (time left in the lock).
4. Blocklist: a delete option for items already in the list, with a 24-hour cooldown
   (so a moment of temptation can't remove a block).

5. Idea (to confirm): 3 protection levels: Normal, Hard, Extreme (Extreme = owner mode).

6. Settings layout: PROTECTION (Owner mode, with Remove inside it: S1), APP (Version +
   What's new list, Uninstall), DEVELOPER (Reset, Test info; hidden before Play). Guide only in
   the top bar (S2). Test info moves into Developer.
7. One lock type only: choose 24 hours / 30 days / 90 days / 365 days (no custom timer).
   It ends by itself; people renew. Any change that weakens it (turn off a switch, delete
   from the blocklist, maybe turn off the lock) waits 24 hours: the temptation killer.
   (Details being confirmed.)

## Built in 2.2 (14 Dec 2026)
- Bug: the app picker keeps coming back: after ticking boxes it asks again and again. Fix: a new
  picker with a search box at the top, tick apps, one Done, each app once.
- Remove the "Block apps" row from "Content blocking" on the Blocking tab: apps already have
  their own place (Blocklist > Apps).
- Bug: long-pressing ANY app on the home screen gets covered (can't open App info, uninstall or
  install other apps). Cause: `dangerScreen`'s launcher rule (the home screen always shows our
  icon's name, so any long-press menu with "uninstall"/"app info" matches). Fix: drop the launcher
  rule; the uninstall lock (device admin) already refuses uninstalling Priyamx Blocker, and its
  App info page in Settings stays covered. Only Priyamx Blocker is protected, never other apps.
- Bug: a blocked word typed in a search box only triggers once (on typing). The word stays in the
  box; coming back from Recents fires no text-change event, so Search then works. Fix: on a
  word hit, clear the box (ACTION_SET_TEXT "") before covering; and on every window event, check
  all editable boxes on screen (not only TYPE_VIEW_TEXT_CHANGED / known URL bars).
- After the friend's PIN turns the lock off: no "Uninstall" popup. Just end the lock
  (Ending.end, keeps owner mode and the uninstall lock) and say "The lock is off". The app stays.
- Remove the "Your blocklist" box (Extra sites / words / apps) from the Blocking tab's setup page:
  the Blocklist tab already has it.
- First-open setup screen: asks every permission one by one (VPN, uninstall lock, battery,
  notifications, usage access, display over apps, Screen guard) before the app can be used.
- (He chose A) Protect the app's permission pages even with no lock; removal only through the
  app's own Uninstall button.

## Built in 2.3 (18 Dec 2026)
- Feedback button in Settings (subjects, opens email).
- Unlock code from support (ends the lock right away). Tested on his phone 18 Dec: works.

## Built in 2.4 (18 Dec 2026)
- Socials section: block YouTube Shorts, Instagram Reels, Facebook Reels, WhatsApp Status
  (user picks each; only that screen, the rest of the app works; also in browsers).
  Phone test 18 Dec: ALL 4 blocked, normal videos/feed/chats still work. Recheck after app updates.

## Phone test 18 Dec 2026 (2.3): ALL work
- Unlock code, Feedback, setup checklist, app picker + search, words erased,
  home screen not covered / other apps can be uninstalled.

## Built in 2.5 and 2.6 (27 Dec 2026), NOT tested on his phone yet
- Schedule: YouTube (site and app) or other sites at set times, during a lock.
- Swipe left/right between tabs. "Unlock code from support" is in Feedback.
- Reset button removed. Two ways out instead (he chose both): ask and wait 24 hours, or type
  150 mixed characters.

- Levels (his request 27 Dec): Normal without Accessibility (Google Pay complains about it), Strict with
  it, each with its list on the screen, and a button to go down at once for the hours he sets (24).
  His rule: if Normal turns out weak or easy to get around, go back to the Accessibility way.

## Waiting
- Ask: what is Difficult? Suggestion: Strict + owner mode + no going down during a lock.
- Ask: a limit on the go-down button (it works at once, so it can be used to get round Strict)?
- Ask: turn off TestReset.ON (updates end the lock)?

## Later (after the core works and is tested on other phones)
- Donation button (UPI) at the bottom of Settings: his decision 27 Dec 2026, keep it out until the
  app works fully and goes to other people. Then ask: his UPI ID (will be public) and the amounts.
- Shared keywords with the PC app (PMX Desktop Blocker): a keyword added on one also appears on the
  other, maybe through a file in his Google Drive. Only after both apps work.
- Final cleanup before Google Play: turn off the test reset, remove the Reset button.
  Also remove or replace the UPI donation button (Play's payment rule: Play Billing only).

## Business plan (future, not to build now)
- Price as low as possible for young people who can't pay.
- No direct earning from the app: find other ways to make money.

## Dropped
- Allow list (he does not need it).
