# Android technical feasibility: sideloaded, local-only kids' journal app with screen-time and no-backend daily email digest (state as of 17 Dec 2026)

Reading notes for the report writer:

- Evidence grades used below. **[P]** = primary page fetched and read this session (developer.android.com). **[S]** = taken from a web-search result summary only; the underlying page was not opened, so treat wording and dates as provisional. **[K]** = general Android engineering knowledge, not verified against a source this session; these are placed under Inferences or Gaps, never under Cited Findings.
- Three hosts could not be reached from this research session and would need to be allowed in the session's network settings to verify: `support.google.com` (Family Link, Play Protect, restricted settings, Gmail app-password help pages), `www.androidauthority.com`, `www.heise.de`. Everything that depends on those is graded [S].
- Country of use (India) is unconfirmed; India-specific points are flagged.

---

## 1. Screen time: UsageStatsManager, PACKAGE_USAGE_STATS, Digital Wellbeing

### Takeaway
Reading per-app foreground time on-device is feasible for a sideloaded app through `UsageStatsManager`, gated by the user-granted "Usage access" special app access; no Play Store presence is needed. The data is the same system store Digital Wellbeing draws on, but it is approximate, short-lived at event granularity, and returns nothing while the device is locked, so the app should snapshot it daily into its own database.

### Cited Findings
- [P] `UsageStatsManager` "provides access to device usage history and statistics. Usage data is aggregated into time intervals: days, weeks, months, and years." — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] "Most methods on this API require the permission android.permission.PACKAGE_USAGE_STATS. However, declaring the permission implies intention to use the API and the user of the device still needs to grant permission through the Settings application. See `Settings.ACTION_USAGE_ACCESS_SETTINGS`." — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] Methods that return data only for the calling package need no permission: `getAppStandbyBucket()` and `queryEventsForSelf(long, long)`. So the app can measure time spent in the journal itself with zero special access. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] `queryUsageStats(int intervalType, long beginTime, long endTime)` returns `List<UsageStats>`; "the begin and end times of the time range may be expanded to the nearest whole interval period", and "a request for data in the middle of a time interval will include that interval". Interval constants: `INTERVAL_DAILY`(0), `INTERVAL_WEEKLY`(1), `INTERVAL_MONTHLY`(2), `INTERVAL_YEARLY`(3), `INTERVAL_BEST`(4). — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] `queryAndAggregateUsageStats(begin, end)` is "a convenience method that queries for all stats in the given range (using the best interval for that range), merges the resulting data, and keys it by package name." — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] `queryEvents(long, long)`: "Events are only kept by the system for a few days." — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] Locked-device behaviour: "Starting from Android R, if the user's device is not in an unlocked state (as defined by `UserManager.isUserUnlocked()`), then null will be returned" for `queryUsageStats`, `queryEvents`, `queryEventStats`, `queryConfigurations`, `queryEventsForSelf`. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] `queryEventStats(...)` aggregates four event types useful for total screen-on time and unlock counts: `SCREEN_INTERACTIVE`, `SCREEN_NON_INTERACTIVE`, `KEYGUARD_SHOWN`, `KEYGUARD_HIDDEN`. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] API churn visible in the current reference: `queryEvents(long, long)` is shown as "Deprecated in API level 10000" (a placeholder level, i.e. a not-yet-numbered release) in favour of `queryEvents(UsageEventsQuery query)`; and a newer `queryAppUsageDuration(AppUsageDurationQuery)` exists that is calendar-aligned ("a day is defined as midnight to midnight local time"), limited to "the past 30 days", and requires a different permission, `Manifest.permission.QUERY_APP_USAGE`. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [S] Flutter wrappers exist: `usage_stats` (v2.0.1; wraps UsageStatsManager, NetworkStatsManager, StorageStatsManager, PackageManager; permission granted from system settings, not a runtime dialog; `queryEventStats` needs API 28+), plus `flutter_app_usage_kit` (v0.1.0, unverified uploader) and `android_usage_stats` (v1.0.0). — [usage_stats on pub.dev](https://pub.dev/packages/usage_stats); [flutter_app_usage_kit](https://pub.dev/packages/flutter_app_usage_kit); [android_usage_stats](https://pub.dev/packages/android_usage_stats)

### Inferences
- The most accurate "today's screen time per app" is built by replaying events (`ACTIVITY_RESUMED` / `ACTIVITY_PAUSED` pairs) for the local-midnight-to-now window rather than trusting `queryUsageStats` buckets, because the bucket boundaries get "expanded to the nearest whole interval" and `INTERVAL_BEST` can silently mix granularities. Since events survive only "a few days", the app must persist a daily summary into its own Room table at each digest run (and opportunistically on every app open). [K for the event-pairing technique; the retention and expansion facts are P above.]
- Because results are `null` while the device is locked, an 8pm background job that fires with the phone locked can get no usage data. The design must tolerate this: capture a snapshot whenever the child opens the app, and have the digest job fall back to the last snapshot and label its timestamp.
- `queryEventsForSelf` needing no permission means "minutes spent journaling" can always be reported even if the child revokes Usage access; a revoked state is itself a useful line in the parent digest (check via `AppOpsManager` for `OPSTR_GET_USAGE_STATS`). [K for the AppOps check.]
- Numbers will not match the Digital Wellbeing dashboard exactly (different day boundaries, different handling of split-screen, picture-in-picture, launcher and system UI packages). Present it to parents as "approximate".

### Gaps
- Exact aggregate retention windows (commonly quoted as roughly 7 daily, 4 weekly, 6 monthly, 2 yearly buckets) are not stated on the fetched reference page; they come from AOSP implementation lore [K] and may differ by OEM. Not verified.
- No public API to read Digital Wellbeing's own data: I found no such API in the fetched reference and believe none exists [K], but I did not locate a primary statement saying so. Treat "no Digital Wellbeing API; UsageStatsManager is the supported route" as a well-founded belief, not a cited fact.
- Which API level introduced `queryAppUsageDuration` / `QUERY_APP_USAGE` and whether a sideloaded third-party app can hold `QUERY_APP_USAGE` at all (it may be signature/privileged or role-gated) was not visible in the fetched text. Do not design around it; use `PACKAGE_USAGE_STATS`.
- OEM differences (One UI, HyperOS, ColorOS/Realme UI, FuntouchOS/OriginOS) in usage-stat accuracy and in where the "Usage access" screen lives: no reliable source found this session. Known practical variance is in menu paths and in OEM cleaners, not in the API contract [K].

---

## 2. Restricted settings (Android 13+) and Android 15 Enhanced Confirmation Mode

### Takeaway
On Android 15 and later, a browser/file-manager-sideloaded app is likely to find the Usage access toggle blocked until the parent performs a one-time "Allow restricted settings" step from the app's App info screen; on Android 13 and 14 the restriction covered only accessibility and notification-listener access. This is a setup-friction issue, not a blocker.

### Cited Findings
- [S] Android 13 introduced Restricted Settings to limit sensitive permissions for apps installed outside an app store's installer; Android Authority reports that the Android 15 Compatibility Definition Document extends the restriction to more items "including overlay and usage access permissions, device admin, and some roles and SMS permissions". — [Android Authority: Android 15 restricted settings](https://androidauthority.com/android-15-restricted-settings-sideloading-3481098)
- [S] The user can still manually allow restricted settings for a sideloaded app. — [9to5Google, 12 Sep 2024](https://9to5google.com/2024/09/12/android-15-sideloaded-apps-restrictions/)
- [S] Enhanced Confirmation Mode (ECM), found in Android 15 beta code, is described as a stricter Restricted Settings that decides exemptions from a preloaded allowlist of installers rather than from which install API was used; it closes the Android 13 loophole where sideloaders used the session-based install API to evade the restriction. — [Android Authority: Enhanced Confirmation Mode](https://www.androidauthority.com/android-15-enhanced-confirmation-mode-3436697)
- [S] Third-party support pages describe Android 15 Usage access as needing an extra "Allow restricted settings" step. — [AdGuard KB: extending restricted settings](https://adguard.com/kb/adguard-for-android/solving-problems/extending-restricted-settings/); [CleanBrowsing guide](https://cleanbrowsing.org/support/mobile/disable-restricted-settings-android)
- [S] Android Authority notes OEMs are only "strongly encouraged" not to offer a way to disable the restriction, so behaviour may vary by OEM. — [Android Authority: Android 15 restricted settings](https://androidauthority.com/android-15-restricted-settings-sideloading-3481098)

### Inferences
- Standard unlock path [K, matches the third-party guides above]: try to enable the restricted toggle once so the "Restricted setting" dialog appears, then Settings > Apps > (the app) > three-dot overflow menu > "Allow restricted settings", authenticate, then return to Settings > Apps > Special app access > Usage access and enable. The onboarding flow in the app should detect the not-granted state and show these steps with a deep link (`Settings.ACTION_USAGE_ACCESS_SETTINGS`, and `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the App info page).
- Because Device Admin is also in the Android 15 restricted list, any "prevent uninstall" design via Device Admin hits the same extra step.

### Gaps
- Could not open Google's own help page on restricted settings (`support.google.com/android/answer/12623953`, host unreachable) to confirm the exact current list and wording.
- Whether an `adb install` is exempt from restricted settings/ECM, and whether `adb shell appops set <package> GET_USAGE_STATS allow` (or the `ACCESS_RESTRICTED_SETTINGS` app-op) still works on Android 15/16/17 builds: widely reported technique [K], not verified this session. Worth a 5-minute test on the actual phone, since it would make setup a one-cable job.
- Whether Android 16/17 changed the restricted list further: no source found.
- Per-OEM behaviour on HyperOS, ColorOS, Realme UI, Funtouch/OriginOS, One UI: not found.

---

## 3. Sideloading in late 2026: developer verification, advanced flow, ADB, Play Protect

### Takeaway
As of December 2026 a private APK can still be sideloaded in India: developer-verification enforcement began 30 Sep 2026 only in Brazil, Indonesia, Singapore and Thailand, and Google's own FAQ says direct sideloads are not yet covered even there. From the 2027 global rollout the family has three sanctioned routes, all workable: a free no-ID "limited distribution" account (up to 50 authorised devices), ADB install (explicitly exempt), or the one-time "advanced flow" (24-hour wait).

### Cited Findings
- [P] "Android developer verification protections take effect in Brazil, Indonesia, Singapore and Thailand on September 30. Any package names not registered by this date will no longer be installable on certified Android devices in those regions." — [Limited distribution guide](https://developer.android.com/developer-verification/guides/limited-distribution)
- [P] But the FAQ (entry last updated 15 Jul 2026) narrows that: "The September 30, 2026 deadline only applies to the specific participating stores. If you distribute your app through other stores, or if users sideload your app directly, these new verification requirements won't apply to your app yet... we still recommend that you plan to complete your verification before the global rollout begins in 2027." — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq). Note the tension between this and the blanket sentence on the limited-distribution page; the FAQ is the more specific statement.
- [P] Scope: "all certified Android devices running Android 8 (API level 26) or higher. These updates are delivered through Google Play services" (updated 10 Nov 2026). Enforcement outside Play applies to "mobile and tablet form factors in the selected regions". — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [P] Limited distribution account: free; "Register apps" and "share apps with up to 50 devices that end-users have explicitly authorized"; sharing works "through a secure handshake process involving QR codes or links, user consent on the device, and registration using the Android Developer Console"; requires a Google Account, 2-Step Verification, a Google payments profile (legal name and address) and a contact email; "you don't need to provide a government ID". Named use case: "Hobbyist — share with family and friends, or for personal use. My apps have no commercial intent." The page states these accounts are "available for everyone". — [Limited distribution guide](https://developer.android.com/developer-verification/guides/limited-distribution)
- [P] Full distribution account costs USD 25; the fee is waived for limited distribution. Limited accounts can be migrated to full, not the reverse. — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [P] ADB: "As a developer, you are free to install apps without verification with ADB." "Apps installed using ADB won't require verification." "There are no changes to how ADB works... The waiting period does not apply to ADB installs." — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [P] Advanced flow (one-time setup, "launching August 2026"): (1) enable developer mode in system settings; (2) confirm you are not being coached; (3) restart the phone and re-authenticate; (4) "one-time, one-day wait", then confirm with biometric or device PIN; (5) install, "with the option of enabling for 7 days or indefinitely"; a warning still appears and the user taps "Install Anyway". Developer options need not stay on afterwards. No ADB command bypasses the 24-hour wait. — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [P] Updates matter: "Unregistered apps can only be installed or updated when the advanced flow is enabled or by using ADB so if the advanced flow is disabled updates to unregistered apps will fail." — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [P] Signing key: "If you lose your signing key you won't be able to register your packages." Registration status is shown in Android Studio (Panda 4 and higher) when generating a signed bundle/APK, and Console/Status APIs exist for CI. — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [S] Global rollout reported as starting January 2027. — [heise online](https://www.heise.de/en/news/Starting-January-2027-Google-expands-Android-developer-verification-worldwide-11534186.html) (page not opened; Google's FAQ says only "2027")
- [S] Secondary coverage states sideloading from websites "is not checked yet in any country" and that `adb install` is not checked. — [Android Authority: how to bypass developer verification](https://www.androidauthority.com/how-to-bypass-android-developer-verification-sideloading-rules-3718002/); [Android Authority: rollout begins](https://www.androidauthority.com/android-developer-verification-rollout-sideloading-flow-3653395/)
- [S] India Play Protect pilot (announced 3 Oct 2024, "enhanced fraud protection"): Play Protect automatically blocks installs from "internet-sideloading sources" (browsers, messaging apps, file managers) when the app declares any of four permissions: `RECEIVE_SMS`, `READ_SMS`, notification-listener binding, and Accessibility. — [Google India blog](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/); [TechCrunch](https://techcrunch.com/2024/10/03/google-pilots-blocking-some-sideloaded-apps-in-india); [9to5Google](https://9to5google.com/2024/10/03/google-blocking-sideloaded-apps-india/)
- [S] The pilot was reported in Jan 2025 as expanding to more regions (India, Brazil, Hong Kong, Kenya, Nigeria, Philippines, South Africa, Thailand, Vietnam). — [Business Standard](https://business-standard.com/technology/tech-news/google-play-protect-s-new-tools-enhances-app-security-on-android-details-125013000970_1.html)

### Inferences
- The journal app needs only `INTERNET`, `PACKAGE_USAGE_STATS`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS` and optionally an exact-alarm permission. None of the four India-pilot trigger permissions is required, so the enhanced-fraud-protection auto-block should not fire. This is a hard design constraint: do not add an AccessibilityService or NotificationListenerService (for example to block apps or read notifications), or installs from a browser/WhatsApp/file manager in India will likely be blocked outright.
- Recommended install plan for a one-family app: build a properly release-signed APK with a stable package name and a keystore that is backed up; install by USB with `adb install` today (works everywhere, exempt from verification and the wait). Before the 2027 global rollout reaches India, register the package under a free limited-distribution account so over-the-air updates (sending the child a new APK) keep working without a cable. Advanced flow is the fallback.
- Debug-signed APKs are a trap: the debug keystore is machine-specific, so a later build from a different CI container cannot update the installed app (signature mismatch forces uninstall, which wipes the local journal). Generate one release keystore once and store it as a CI secret. [K]

### Gaps
- Exact India enforcement date in 2027: Google's FAQ gives only "global rollout in 2027"; "January 2027" is from one secondary source not opened.
- Current (late 2026) status and scope of the India enhanced-fraud-protection pilot, and whether its trigger-permission list has grown (for example to include usage access): no post-2025 source found.
- Generic Play Protect behaviour for an unknown, never-seen APK (the "send app for a security check?" / "unsafe app blocked" prompts) could not be verified because `support.google.com` was unreachable. Expect at least one scan prompt at install [K].
- Whether OEM installers on HyperOS/ColorOS add their own extra sideload warnings or account requirements: not researched.

---

## 4. Google Family Link on the child's phone

### Takeaway
If the phone is supervised by Family Link, sideloading is off by default but the parent can enable it per device ("Apps from unknown sources") in the Family Link app; this is reported by third-party guides, not confirmed from Google's own pages this session. I found no evidence of any Family Link API that exposes screen-time data to third-party apps.

### Cited Findings
- [S] In the Family Link parent app: choose the child > Signed-in devices > the device > turn on "Apps from unknown sources"; the same screen has toggles for Developer options and Add/remove user. A web route via g.co/YourFamily is also described. The on-device "Install unknown apps" special access must then also be granted to the installing app (file manager/browser). — [Bark help: Install Bark on Androids supervised with Family Link](https://support.bark.us/en/articles/13461179-install-or-update-bark-on-androids-supervised-with-family-link)
- [S] A Google community thread describes the same two-step pattern (parent-side toggle, then Settings > Special app access > Install unknown apps on the child's phone). — [Google Search Community thread](https://support.google.com/websearch/thread/250547625/parent-needed?hl=en)
- [S] One third-party guide says a greyed-out option on the child's device after the parent enables it usually indicates a sync delay. Single low-authority source. — [techgf.com](https://techgf.com/how-to-allow-third-party-app-installation-in-family-link-for-kids/)

### Inferences
- Since Family Link exposes a parent toggle for Developer options, USB debugging (and therefore `adb install`) on a supervised device is presumably blocked until the parent enables that toggle. Both sideload routes therefore run through a parent-controlled switch, which suits this project: the parent is the installer.
- After installing, the parent should turn "Apps from unknown sources" and Developer options back off so the child cannot sideload other things. Note the interaction with section 3: with unknown sources off, future APK updates need the toggle flipped again.
- Family Link's own daily limits/bedtime lock can prevent the journal app from being opened or from running at 8pm if the device is locked for bedtime; the parent should mark the journal as "Always allowed" in Family Link. [K; verify in the app.]
- Family Link and this app are complementary: Family Link remains the enforcement tool (limits, app approval); the journal only reports usage via `UsageStatsManager`.

### Gaps
- No official Google help text was readable (host unreachable) to confirm the toggle names and locations as of late 2026; Family Link menus have moved between versions.
- Whether ADB install works on a supervised account, and whether Family Link shows a parent-approval prompt for sideloaded (non-Play) apps: no source found. Needs a hands-on test.
- "Family Link exposes no screen-time API to third parties": absence of evidence only; I found no such API and believe none exists [K], but have no primary citation.
- Whether a supervised (under-13) Google account can itself be used for a limited-distribution device authorisation handshake: unknown.

---

## 5. Sending the daily email with no developer backend

### Takeaway
SMTP straight from the phone to `smtp.gmail.com` using a dedicated family Gmail account and an app password is the option that best meets "no server, automatic, only talks to email", and app-password SMTP is reported as still working in 2026, with the caveat that Google is steering towards OAuth and has announced no retirement date. All sources for this section are vendor guides, not Google documentation.

### Cited Findings
- [S] App passwords are "currently the only password-based SMTP authentication method for personal Gmail accounts"; generating one requires 2-Step Verification. — [Nylas: Gmail SMTP settings](https://developer.nylas.com/docs/cookbook/email/gmail-smtp-settings/); [Nodemailer: Using Gmail](https://nodemailer.com/guides/using-gmail)
- [S] "The smtp.gmail.com server still accepts connections on ports 587 and 465 as of May 2026"; Gmail SMTP itself is not being deprecated. — [Tomba: Gmail SMTP setup 2026](https://tomba.io/blog/gmail-smtp-setup)
- [S] Plain account-password ("less secure apps") login is gone: consumer toggle removed in 2022; Workspace basic auth phased out across 2024 to 2025. — [WP Mail SMTP: Gmail less secure apps](https://wpmailsmtp.com/gmail-less-secure-apps/)
- [S] App passwords are revoked automatically when the Google account password changes. Free accounts are limited to about 500 emails/day. — [Nylas: Gmail SMTP settings](https://developer.nylas.com/docs/cookbook/email/gmail-smtp-settings/)
- [S] One vendor article claims Google is moving to phase out app passwords in favour of OAuth 2.0; another developer write-up says retirement is likely "at some point" with no date. No official retirement date found. — [Mailbird: Gmail OAuth changes](https://www.getmailbird.com/gmail-oauth-changes-app-password-phase-out/); [dev.to write-up](https://dev.to/likhit/i-tried-to-send-emails-using-gmail-smtp-heres-what-actually-worked-2ec1)
- [S] `EncryptedSharedPreferences` (androidx.security:security-crypto) was added in 1.0.0 and deprecated in 1.1.0; official docs point to plain `SharedPreferences` and, for `MasterKey`, to a `KeyGenerator` backed by AndroidKeyStore. Community guidance is DataStore plus Tink with a Keystore-held key. — [EncryptedSharedPreferences reference](https://developer.android.com/reference/androidx/security/crypto/EncryptedSharedPreferences); [ProAndroidDev 2026 migration guide](https://proandroiddev.com/goodbye-encryptedsharedpreferences-a-2026-migration-guide-4b819b4a537a); [community fork](https://github.com/ed-george/encrypted-shared-preferences)

### Inferences
Option comparison (engineering judgement [K] except where the cited facts above apply):

| Option | Automatic? | Server involved | Main risk | Verdict |
|---|---|---|---|---|
| (a) SMTP + Gmail app password, dedicated sender account | Yes | Only Google's SMTP | Long-lived secret on the child's phone; app password voided by password change; possible future deprecation | Recommended |
| (b) Gmail API + on-device OAuth | Yes after consent | Google only | Needs a Google Cloud project; `gmail.send` is a sensitive scope; unverified/"testing" OAuth apps have refresh tokens that expire after about 7 days, breaking silent sends; adds Google Play services/sign-in dependency | Fallback if app passwords are retired |
| (c) `ACTION_SENDTO` / `ACTION_SEND` intent | No, needs a tap in an email app, and the child sees/edits the draft | None | Not automatic; depends on a mail app signed in on the child's phone | Keep as a manual "Send now" backup button |
| (d) EmailJS / Resend / Brevo / Mailgun HTTP APIs | Yes | A third-party company's servers | API key embedded in APK; journal content passes through a third party; free tiers change; sender-domain verification usually needed | Rejected: violates the "nowhere except the parents' email" intent |

- For (a), use a brand-new Gmail account created only for this purpose (for example "ourfamily.journal@..."), never a parent's main account: the app password grants full mail access to that account (IMAP read as well as send), so a throwaway account bounds the damage if the phone is lost or the child extracts the secret. Parents add the sender to contacts to avoid spam-foldering.
- Library: Jakarta Mail in its Eclipse Angus implementation (`org.eclipse.angus:angus-mail`, with the `jakarta.mail` API) is the maintained JavaMail line and has an Android-compatible artifact; alternatively Simple Java Mail on top of it. Connect with implicit TLS on 465 or STARTTLS on 587 and require certificate validation. [K; artifact coordinates and Android compatibility should be checked at build time.]
- Secret storage: do not hard-code the app password in the APK (anyone with the APK could extract it). Have the parent type it once in the PIN-protected setup screen; encrypt it with an AES-GCM key generated in AndroidKeyStore (non-exportable) and store the ciphertext in DataStore/SharedPreferences. Avoid new code on deprecated `EncryptedSharedPreferences`. This protects against file copying/backups; it does not protect against a rooted device, which is acceptable for this threat model.
- Reliability pattern: write each day's digest to a local "outbox" table first, then attempt send; retry with backoff when the network returns; mark sent only on SMTP 250. A missed 8pm is then delivered late rather than lost, and the digest can say "generated 20:00, sent 21:14".
- Privacy note for the report: email is not end-to-end encrypted; the child's entries will sit in three Gmail mailboxes (sender's Sent, two parents' inboxes). That is the accepted data flow, and it should be stated plainly to the parents.

### Gaps
- Google's official app-password page (`support.google.com/accounts/answer/185833`) could not be opened; current eligibility rules (for example unavailability with Advanced Protection or some account types) and any announced end date are unverified.
- Whether Gmail flags repeated automated sign-ins from a phone on changing mobile IPs as suspicious: no source found.
- Gmail API OAuth specifics (7-day refresh-token expiry for apps in "testing", verification requirements for `gmail.send`) are from general knowledge [K], not verified this session.

---

## 6. Reliable daily scheduling (8pm digest)

### Takeaway
Use belt and braces: a daily exact alarm (`setExactAndAllowWhileIdle` or `setAlarmClock`, re-armed after every fire and on boot) that enqueues an expedited/network-constrained WorkManager job, plus a catch-up check on every app open. On Xiaomi/Realme/Oppo/Vivo/Samsung skins the parent must also whitelist the app (autostart, unrestricted battery), because OEM task killers defeat standard scheduling.

### Cited Findings
- [P] Inexact alarms: on Android 12+, `set()`, `setInexactRepeating()`, `setAndAllowWhileIdle()` fire "within one hour of the supplied trigger time, unless any battery-saving restrictions are in effect such as battery saver or Doze". `setWindow()` windows under 10 minutes are clipped to 10 minutes for apps targeting Android 12+. All repeating alarms are inexact since Android 4.4. — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] Exact options in rising priority: `setExact()` ("as long as other battery-saving measures aren't in effect"), `setExactAndAllowWhileIdle()` ("even if battery-saving measures are in effect"), `setAlarmClock()` ("the system never adjusts their delivery time... leaves low-power modes if necessary"). — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] Apps targeting Android 12+ must declare an "Alarms & reminders" permission or get a `SecurityException`. `USE_EXACT_ALARM` (target 33+): "granted automatically", "cannot be revoked by the user", "subject to an upcoming Google Play policy", limited use cases. `SCHEDULE_EXACT_ALARM`: "granted by the user", and "is not pre-granted to fresh installs of apps targeting Android 13 (API level 33) and higher". Check with `canScheduleExactAlarms()`; request with `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`; when revoked "your app stops, and all future exact alarms are canceled"; listen for `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] "Exact alarms aren't affected by foreground service launch restrictions." — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] "By default, all alarms are canceled when a device shuts down"; re-arm in a `BOOT_COMPLETED` receiver with `RECEIVE_BOOT_COMPLETED`, which "only works if the app has already been launched by the user at least once". — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] In Doze, "any scheduled alarms are deferred until the device exits Doze" unless an exact alarm is used, or WorkManager expedited work. For longer work, "schedule it using WorkManager or JobScheduler from your alarm's BroadcastReceiver". WorkManager periodic work supports a repeat interval and a `flexInterval` (15 minutes minimum). — [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)
- [P] App Standby buckets throttle background work for rarely used apps: buckets above ACTIVE have "jobs and alarms may be deferred"; above FREQUENT "may additionally have network access limited"; RARE apps get network "at a minimum, once a day". An app the child opens daily stays in ACTIVE/WORKING_SET. `getAppStandbyBucket()` lets the app report its own bucket. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [S] OEM killers: "No plugin can override the OEM's battery manager"; dontkillmyapp.com is the canonical per-vendor reference. — [flutter_workmanager troubleshooting](https://docs.page/fluttercommunity/flutter_workmanager/troubleshooting)
- [S] Xiaomi/Vivo default third-party apps to an "optimized" battery setting, and setting "no restrictions" lets WorkManager run; autostart is typically off by default on Xiaomi and similar. Oppo and Vivo are described as running periodic cleanup sweeps that kill background processes even with a foreground service. On Chinese ROMs WorkManager can be delayed by several hours. — [Stack Overflow mirror: periodic work on Xiaomi](https://kiwix.lema.org/stackoverflow.com_en_all_2023-11/questions/68003143/unique-periodic-work-manager-not-working-in-xiaomi-phone); [dev.to: keeping services alive against OEM aggression](https://dev.to/haseebthedev0/keeping-android-background-services-alive-against-oem-aggression-41l4); [Biolovision per-brand guide](https://help.biolovision.net/Keep_Background_Services_Alive_on_Android_(by_Brand))

### Inferences
- Because the app is not on Play, the "Google Play policy" restriction on `USE_EXACT_ALARM` does not bind a sideloaded app; declaring `USE_EXACT_ALARM` gives an auto-granted, non-revocable exact-alarm capability with no settings trip. Declare `SCHEDULE_EXACT_ALARM` with `maxSdkVersion="32"` alongside for Android 12 devices. (Reading of the cited rules; the policy is a store rule, not an OS check.)
- Concrete recipe: (1) at 20:00 local, `AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, ...)` to a `BroadcastReceiver`; (2) receiver immediately re-arms tomorrow's alarm and enqueues a unique `OneTimeWorkRequest` with `NetworkType.CONNECTED`, expedited, exponential backoff; (3) the worker builds the digest, saves to outbox, sends SMTP; (4) a `PeriodicWorkRequest` (for example every 6 h) acts as a watchdog that re-arms the alarm and flushes unsent outbox rows; (5) `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` receivers re-arm; (6) on every app launch, run "if today's digest is unsent and it is past 20:00, send now". [K for WorkManager API specifics.]
- The strongest reliability lever is behavioural, not technical: make the evening journal entry the natural trigger. If the child's "finish today's quest" tap performs or schedules the send while the app is in the foreground, OEM background killers are irrelevant. The background path then only covers days he does not open the app, which is itself worth reporting ("no entry today").
- Parent setup checklist per skin [K, menu names vary by version; link dontkillmyapp.com in the setup guide]: Xiaomi HyperOS: Autostart on, Battery saver "No restrictions", lock the app in Recents. Realme UI / ColorOS: Auto-launch on, "Allow background activity", lock in Recents. Vivo FuntouchOS/OriginOS: Autostart on, high background power consumption allowed. Samsung One UI: Battery "Unrestricted", add to "Never sleeping apps". All: `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (permission `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), which is fine for a non-Play app.
- Force-stopping the app (swipe-kill on some OEM skins equals force-stop) cancels alarms and jobs until the next manual launch [K]. The parents' digest should therefore include a "last successful send" line, and a missing email is itself the signal.

### Gaps
- dontkillmyapp.com was not opened directly; per-vendor steps above are from memory and secondary summaries and should be verified against the site for the actual phone model and OS version.
- Exact Doze allowance for `setExactAndAllowWhileIdle` (commonly cited as about one per 9 to 15 minutes per app) is not on the fetched page [K]; irrelevant for one alarm a day.
- Any Android 16/17 changes to job quotas or alarm behaviour were not researched.

---

## 7. Local-only storage and provable network minimalism

### Takeaway
Room/SQLite in app-private storage with backups disabled is sufficient; SQLCipher adds little against the realistic threats here. Android has no manifest mechanism that whitelists a single hostname, so "only talks to smtp.gmail.com" must be achieved by construction (no SDKs, one socket call site) and demonstrated by inspection rather than enforced by the OS.

### Cited Findings
- No findings in this section were verified against a fetched source this session; see Inferences and Gaps.

### Inferences (all [K], canonical doc locations given for verification, not fetched)
- Storage: Room over SQLite in `Context.getDatabasePath()` (app-private, sandboxed, file-based encryption at rest on all modern devices). SQLCipher protects only against someone reading the app's data directory, which needs root or a device exploit; it adds APK size and key-management complexity. Reasonable position: skip SQLCipher, encrypt only the SMTP secret via Keystore.
- Backups: set `android:allowBackup="false"` and, for Android 12+, supply `android:dataExtractionRules` excluding everything from cloud backup and device transfer, so journal text never reaches Google Drive backup. Trade-off to surface: with no backup, a lost/reset phone or an uninstall loses all history; mitigate with a parent-triggered encrypted export file, and note that the daily emails are themselves an off-device archive. Docs: `https://developer.android.com/identity/data/autobackup`.
- Manifest permissions: `INTERNET`, `ACCESS_NETWORK_STATE` (WorkManager network constraint), `PACKAGE_USAGE_STATS` (with `tools:ignore="ProtectedPermissions"`), `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, `USE_EXACT_ALARM`, optional `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. No storage, contacts, location, SMS, accessibility or notification-listener permissions.
- Network Security Config (`res/xml/network_security_config.xml`) can forbid cleartext (`cleartextTrafficPermitted="false"`) and pin or restrict trust anchors per domain, but it is not a firewall and does not constrain raw sockets or restrict which hosts may be contacted. Docs: `https://developer.android.com/privacy-and-security/security-config`.
- How to make "only smtp.gmail.com" credible: (1) dependency list contains no Firebase, Crashlytics, analytics, ads, remote-config, Google Fonts downloadable-fonts or WebView content; bundle fonts, Lottie/Rive animation files and images in the APK; (2) exactly one class opens a network connection, with the hostname a constant; (3) parents can verify independently with a local-VPN traffic monitor (for example PCAPdroid or NetGuard) or a DNS log on the home router, expecting only `smtp.gmail.com:465/587`; (4) publish the dependency tree (`./gradlew app:dependencies`) in the handover notes.
- Cross-platform stacks make this harder to guarantee: Expo/React Native and Capacitor templates commonly ship update-check, telemetry or WebView components that phone home unless removed; native Kotlin with a minimal dependency list is the easiest to audit.
- Google Play services' own traffic and Play Protect's app scan are outside the app's control and are not "the app's" traffic; say so to avoid over-promising.

### Gaps
- None of the above was checked against current docs this session; all are stable, long-standing behaviours but should be confirmed during the build (particularly `dataExtractionRules` syntax for the target SDK).

---

## 8. Build stack choice

### Takeaway
Native Kotlin with Jetpack Compose is the lowest-risk choice: every critical capability here (UsageStatsManager, exact alarms, WorkManager, Keystore, boot receivers, SMTP) is a first-party Android API, and Compose plus Lottie/Rive covers game-like animation. Flutter is a credible second choice with ready-made usage-stats plugins; React Native/Expo and Capacitor/PWA add native-bridge work and auditing burden for no benefit on a single-platform, single-family app.

### Cited Findings
- [S] Flutter has Android usage-stats plugins on pub.dev (`usage_stats` 2.0.1, `flutter_app_usage_kit` 0.1.0, `android_usage_stats` 1.0.0, `package_usage_stats` 0.0.3); maturity varies and some are from unverified uploaders. — [usage_stats](https://pub.dev/packages/usage_stats); [flutter_app_usage_kit](https://pub.dev/packages/flutter_app_usage_kit); [package_usage_stats](https://pub.dev/packages/package_usage_stats)
- [S] The Flutter WorkManager plugin's own troubleshooting page concedes OEM battery managers cannot be overridden by any plugin. — [flutter_workmanager troubleshooting](https://docs.page/fluttercommunity/flutter_workmanager/troubleshooting)
- [P] Android Studio Panda 4+ and Console/Status APIs surface developer-verification registration status at signing time, and Google states the APIs are designed for CI/CD pipelines; relevant to building in CI. — [Developer verification FAQ](https://developer.android.com/developer-verification/guides/faq)

### Inferences ([K])
| Stack | UsageStatsManager | Scheduling/boot/alarms | Animation | Network auditability | Verdict |
|---|---|---|---|---|---|
| Kotlin + Jetpack Compose | Direct API | Direct (AlarmManager, WorkManager) | Compose animation, Lottie-Compose, Rive, Canvas | Best (smallest dependency set) | Recommended |
| Flutter | Plugin or ~50 lines of platform channel | Plugins (`workmanager`, `android_alarm_manager_plus`) with headless-isolate quirks | Excellent (Rive, Flame, Lottie) | Good | Viable alternative |
| React Native / Expo | No well-known maintained module found; custom native module, and Expo needs a dev build/prebuild (not Expo Go) | Headless JS is fragile under OEM killers | Good (Reanimated, Skia, Lottie) | Weaker (expo-updates etc. must be stripped) | Not recommended |
| Capacitor / PWA wrapper | Custom plugin; a pure PWA cannot access usage stats at all | Background work must be native anyway | CSS/Canvas; WebView performance varies on budget phones | Weaker | Not recommended |

- Headless build in a Linux container is routine: JDK 17+, Android command-line tools (`sdkmanager "platform-tools" "platforms;android-NN" "build-tools;X.Y.Z"`), Gradle wrapper, `./gradlew assembleRelease`. No emulator or Android Studio needed to produce an APK. Network access to `dl.google.com`, `maven.google.com` and Maven Central is required at build time.
- Signing: create one release keystore with `keytool`, keep it out of the repo (CI secret) and back it up; sign with `apksigner` (v2/v3 schemes). A self-signed key is normal for Android and is exactly what limited-distribution registration expects. Losing it means no updates in place and, per Google's FAQ, no ability to register the package.
- What cannot be done in a cloud container: on-device verification. Usage access, restricted-settings behaviour, OEM battery killers and the SMTP send must be tested on the real phone; an emulator covers UI only. Plan for a parent-run on-device checklist.
- Choose and freeze the `applicationId` early (for example a personal reverse-domain name); it is what gets registered for developer verification.

### Gaps
- Did not find (the one search run returned Flutter results only) a maintained Expo/React Native usage-stats module; absence is not confirmed.
- Current Android Gradle Plugin / compileSdk / target SDK versions for late 2026 and any Android 17 target-SDK behaviour changes were not researched.
- Whether the latest Android refuses to install APKs targeting very old SDK levels is known behaviour [K] but the current minimum was not checked; target the current SDK.

---

## 9. Parent PIN area and tamper resistance

### Takeaway
An in-app parent PIN gate for settings is straightforward and sufficient for configuration. Preventing a determined 10-year-old from uninstalling the app or revoking Usage access is not realistically achievable for a sideloaded app without Device Owner provisioning (factory reset) or Family Link; the practical design is tamper-evidence: the digest (or its absence) tells the parents.

### Cited Findings
- [S] Android 15's expanded restricted settings include "device admin" for sideloaded apps, adding friction to any Device Admin approach. — [Android Authority: Android 15 restricted settings](https://androidauthority.com/android-15-restricted-settings-sideloading-3481098)
- [P] Usage access is a user-controlled Settings grant ("the user of the device still needs to grant permission through the Settings application"), so the user of the device can also withdraw it. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [P] `queryEventsForSelf` and `getAppStandbyBucket` work without the permission, so the app can still report its own usage and health after a revocation. — [UsageStatsManager reference](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [S] Family Link gives parents per-device toggles (unknown sources, developer options, add/remove user) and app management on a supervised device. — [Bark help](https://support.bark.us/en/articles/13461179-install-or-update-bark-on-androids-supervised-with-family-link)

### Inferences ([K])
- Parent PIN: store a salted slow hash (PBKDF2/Argon2) of a 4 to 6 digit PIN, rate-limit attempts, gate: email recipients, SMTP credentials, digest time, export/erase, and the "what parents can see" screen. Optionally allow parent biometric via `BiometricPrompt` only if the parent's fingerprint is enrolled on the child's phone. Do not expose the SMTP secret in UI after entry.
- Device Admin (`DevicePolicyManager` + `DeviceAdminReceiver`): an active admin app cannot be uninstalled until deactivated, but the user can deactivate it in Settings without a password; legacy Device Admin policies have been progressively deprecated since Android 9/10. It is a speed bump only, and on Android 15+ it is a restricted setting for sideloaded apps.
- Device Owner (via `adb shell dpm set-device-owner` or QR provisioning) can truly block uninstall (`setUninstallBlocked`) and lock settings, but requires a device with no accounts (in practice a factory reset), conflicts with Family Link supervision, and turns a journal into a device-management product. Out of proportion for this project.
- Proportionate tamper-evidence instead: (1) digest includes "Usage access: granted / revoked since HH:MM" and "last app open"; (2) no email by 9pm is the signal that the app was uninstalled, force-stopped or offline; (3) uninstall wipes local data, but prior days already sit in the parents' inboxes; (4) if the phone is under Family Link, parents can additionally require approval for app changes and see screen time there as a cross-check.
- Design tension to raise with the parent: the product goal is engagement and honest reflection. Heavy lock-down and covert monitoring work against that with a 10-year-old; being open with him that Mum and Dad get a daily summary, and showing him what it contains, is both more robust technically and better for trust.

### Gaps
- No primary source fetched for Device Admin deprecation status or Device Owner provisioning rules as of Android 16/17.
- Whether Family Link can block uninstall of a sideloaded (non-Play) app specifically: not found.

---

## Cross-cutting summary for the report writer

- Feasible overall: yes. Recommended architecture: native Kotlin + Compose; Room local store with backups off; `UsageStatsManager` snapshots persisted daily; exact alarm + WorkManager + on-open catch-up; SMTP via Angus/Jakarta Mail to `smtp.gmail.com` using a dedicated Gmail account's app password held under an AndroidKeyStore key; release-signed APK built in CI; install by ADB now, register under a free limited-distribution account before the 2027 global verification rollout.
- Three things most likely to bite, in order: (1) OEM background killing on HyperOS/ColorOS/Realme UI/Funtouch making the 8pm send late or absent; (2) Android 15+ restricted-settings friction when granting Usage access to a sideloaded app; (3) dependence on Gmail app passwords, which work in 2026 but have no guaranteed future.
- Hard constraints discovered: never declare SMS, notification-listener or accessibility permissions (India Play Protect auto-block); keep one stable signing key and package name; usage data is unavailable while the phone is locked and event detail lasts only "a few days".
- Not verifiable this session and worth a hands-on test on the actual phone: ADB install under Family Link; `adb shell appops` grant of usage access; the exact restricted-settings flow on the phone's Android version/skin; Play Protect prompts for an unknown APK.
- Unreachable hosts that limited verification: `support.google.com`, `www.androidauthority.com`, `www.heise.de`.
