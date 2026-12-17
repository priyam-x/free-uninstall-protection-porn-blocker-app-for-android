# Priyamx Blocker: plan for Google Play (11 Dec 2026)

Model: free app + paid Premium subscription (Google Play Billing, Google keeps 15%).
Check every Google rule below in the Play Console when we get there: the rules change often.

## Decision first
- **Package name.** It can never change after the first upload. Today it is
  `app.focusguard.phone`. Option: `com.priyamx.blocker` before publishing (his phone then
  needs one fresh install, not an update).

## Step 1: clean the app (builder)
- Turn off the testing reset (`core/TestReset.ON = false`) and the remove-app X.
- Move the signing key out of the repo. Use Play App Signing with a new upload key.
- Target the newest Android version Play asks for. Build an .aab (Play needs it, not .apk).
- Accessibility: an in-app screen that says plainly what it reads and why, with an
  "I agree" button, before sending the user to the switch (Play requires this).
- Battery: open the battery settings page instead of the direct "ignore optimization"
  request (Play limits that permission).
- Owner mode: hide it in the Play version (needs a computer, not for normal users).
- Credits screen: StevenBlack hosts list (MIT), CleanBrowsing, Cloudflare.
- Check CleanBrowsing's terms for paid apps; maybe their paid plan, or our own list only.
- Privacy policy page (can live on priyamx.com): nothing the app reads leaves the phone.

## Step 2: Premium (builder)
- Free: adult-site blocking, date lock, uninstall lock, blocked words.
- Premium ideas: friend PIN, time delay, locks longer than 7 days, app blocking,
  Reels/Shorts blocking (from `later-features.md`).
- Google Play Billing for the subscription. Price: his choice (e.g. Rs 99 a month).

## Step 3: Play Console (owner)
- Developer account: $25 once, identity check.
- Forms: Data safety, Accessibility declaration, VPN declaration, foreground service
  ("special use") declaration, content rating, store listing, screenshots, icon.

## Step 4: testing (owner + friends)
- New personal accounts must run a closed test first (about 12 testers for 14 days).
- Test on several phones, not only realme.

## Step 5: launch
- Send for review. Fix what Google asks. Then release.
