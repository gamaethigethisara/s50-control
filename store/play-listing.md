# S50 Control – Google Play listing kit

Everything to paste into Play Console. Upload `S50Control-play.aab` (from the latest GitHub release) as the app bundle.

## Store listing

**App name** (max 30): `S50 Control – 4G Router`

**Short description** (max 80):
`Manage your ZLT S50 4G router: signal, data usage, band lock, Wi-Fi and SMS.`

**Full description:**

```
S50 Control is a simple, modern app for managing a ZLT S50 4G router from your phone. Connect to the router's Wi-Fi, sign in with your router's username and password, and everything is one tap away.

HOME
• Live download and upload speed
• Signal strength (RSRP, RSRQ, SINR) and the connected LTE bands, with carrier aggregation
• Data used since the router started
• CPU, memory and storage of the router
• Connected devices

BAND LOCK
• See every LTE band your router supports
• Lock to one or more bands with one tap, or go back to automatic

DATA USAGE
• Monthly usage, plan size and data left, as counted by the router
• Set your plan in MB, GB or TB, a warning level, and stop the internet at the limit

WI-FI
• Change the network name and password for 2.4 GHz and 5 GHz
• Turn each network or WPS on or off, hide the network name

MESSAGES
• Read, send and delete SMS on the router's SIM card
• Check your balance with USSD codes

SETTINGS
• Mobile data, roaming and airplane mode
• Network mode (4G only, 4G/3G, automatic)
• UPnP, DDoS protection, DMZ and remote access port
• Scheduled and manual restart
• Light, dark or system theme
• Xray plugin control for routers that have it installed

TRY IT WITHOUT A ROUTER
Tap "Try the demo" on the sign-in screen to explore the app with sample data.

PRIVACY
The app talks only to your router on your local network. Your password is stored encrypted on your phone, and only if you choose to stay signed in.

S50 Control is an independent app. It is not made by, endorsed by or affiliated with ZLT, Tozed or any mobile operator.
```

**App icon:** `store/icon-512.png` (512×512)
**Feature graphic:** `store/feature-graphic-1024x500.png`
**Phone screenshots:** 2–8 screenshots, taken in demo mode (Home, Bands, Data, Wi-Fi, Settings). Demo mode uses sample names and numbers, so no personal data appears.

**Category:** Tools
**Contact email:** your email (required by Play; shown on the listing)
**Website:** https://gamaethigethisara.github.io/s50-control/
**Privacy policy:** https://gamaethigethisara.github.io/s50-control/privacy-policy.html

## App content (Policy → App content)

**Privacy policy:** the URL above.

**App access:** choose "All or some functionality is restricted" and add instructions:
```
The app controls a ZLT S50 4G router on the local Wi-Fi network, so a real router is needed to sign in.
To review every screen without a router, tap "Try the demo (no router needed)" on the sign-in screen.
Demo mode shows sample data and works offline. Tap Settings → Exit demo to return.
```

**Ads:** Yes, the app contains ads.

**Content rating:** fill in the questionnaire as a utility/tool app: no violence, no sexual content, no gambling, no user-generated content shared with others, no location sharing. Expected rating: Everyone / PEGI 3.

**Target audience:** 18 and over (or 13+). Do not select ages under 13.

**News app:** No. **Government app:** No. **Financial features:** none.

**Data safety:**
- Does the app collect or share user data? **Yes** (because of the Google Mobile Ads SDK).
- Is all data encrypted in transit? **Yes**.
- Can users request deletion? **No** (the app itself keeps nothing on a server).
- Data types (all from the Google Mobile Ads SDK, check them against Google's "Google Mobile Ads SDK data disclosure" page when you fill the form):
  - Location → Approximate location (from IP address): Collected, purpose Advertising, Analytics, Fraud prevention.
  - App activity → App interactions: Collected, purpose Advertising, Analytics.
  - App info and performance → Crash logs, Diagnostics: Collected, purpose Analytics, Fraud prevention.
  - Device or other IDs: Collected, purpose Advertising, Analytics, Fraud prevention.
- The router password, Wi-Fi details, SMS and router data stay on the phone and the router. They are not collected (they never leave the device to the developer or a third party).

**Advertising ID:** Yes, the app uses the advertising ID (for ads).

## AdMob (when ready)

1. Create an AdMob account and add the app as "Published on Google Play" (after it is live) with package `lk.thisara.s50control`.
2. Create one **Banner** ad unit.
3. In GitHub: repository → Settings → Secrets and variables → Actions → **Variables** tab → add
   `ADMOB_APP_ID` (looks like `ca-app-pub-1234567890123456~1234567890`) and
   `ADMOB_BANNER_ID` (looks like `ca-app-pub-1234567890123456/1234567890`).
4. Run the workflow again; upload the new `S50Control-play.aab` as an update. Banners then appear on Home and Data.
5. In AdMob → Privacy & messaging, create a GDPR consent message (the app already shows it where required).
6. Add `app-ads.txt` with the line AdMob gives you to `docs/app-ads.txt` on the website.

Until the variables are set, the Play build shows no ads at all.

## Personal developer account testing rule

New personal accounts must run a closed test with at least 12 testers opted in for 14 days in a row before applying for production:
1. Testing → Closed testing → create a track, upload the AAB.
2. Add testers' Gmail addresses (an email list), save, and share the opt-in link with them.
3. Each tester opens the link, taps "Become a tester", installs the app from Play and keeps it for 14 days.
4. After 14 days: Dashboard → Apply for production.
