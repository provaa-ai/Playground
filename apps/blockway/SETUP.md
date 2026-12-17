# Duggu's Journal: setup

Duggu's Journal is a study journal that plays like a game. It runs only on his phone and has no accounts, ads or analytics. It connects to two places, both over encrypted connections:

- **Gmail**, to send the evening email.
- **The family's GitHub release repo**, to download updates. It only reads files there; nothing about him is uploaded.

## Two kinds of build

| Build | Who gets it | What it contains |
|---|---|---|
| **First-install APK** | Sent privately to him | The family settings from `preset.properties`: his first name, the parent's address, the journal's own sending Gmail address, and the grown-ups PIN (stored as a salted hash). |
| **Public update APK** | The release repo | No family settings. Settings already on his phone stay through updates. |

`preset.properties` and the signing key are never committed.

## What he does on his phone (about 10 minutes)

1. **Install the APK.** Tap the file. If asked, allow **Install unknown apps** for the app he opened it from. If Play Protect warns, tap **More details**, then **Install anyway**.
2. **Welcome screens.** His name is already filled in. Next comes **"The deal with your parents"**. It tells him exactly what his parents see: everything he writes, his ratings, homework and screen time. Nothing in the app is private.
3. **Connect the email.** The log is sent from a Gmail account the parent owns and uses only for the journal. The parent sets it up once:
   1. Turn on 2-Step Verification for that account, using the parent's phone number.
   2. Create an app password at myaccount.google.com/apppasswords.
   3. Send him the 16 letters privately.

   He pastes them in and taps **Connect and send a test**, and the parent gets a test email right away. The sending address is built in and locked. If he skips this step, camp keeps showing a **Connect email** card. To cut off sending, the parent deletes that app password.
4. **Two switches.**
   - **Usage access** lets the app show screen time. If it's greyed out on his phone, see "Trouble" below.
   - **Battery: No restrictions**, plus **Autostart** in Settings, Apps, Manage apps, so the 8 pm email goes out.
5. **Start playing.**

The grown-ups area (the lock icon at camp) needs the PIN. Only the parent knows it, so where the email goes can't be changed without it.

## How it works for him

- **Camp** shows his five companions, one per subject. They grow as he studies and never lose levels.
- **Trips** are focus timers of 10, 15 or 20 minutes. Leaving the app pauses the trip; turning the screen off doesn't.
- After a trip comes the **crafting table**. He first writes what he remembers, without looking at his book. Then he rates how well he understands it. Every rating earns the same ore, so he has no reason to fake it.
- Topics rated low come back as **recall quests**: 1, 2, 3 or 7 days later, depending on the rating.
- He can earn at most **8 ore a day**. **Boosts** from the grown-ups area are extra and don't count toward that limit.
- **Journal**: mood, the coolest thing he learned, the hardest part, and what distracted him.
- **Screen time**: where his phone time went, against the agreed target (2 h by default).

## The evening email

The email includes:
- his trips, what he wrote and how he rated them;
- a highlighted box for anything he's lost on;
- homework, his journal and screen time by app;
- a weekly summary on Sundays, plus a backup file of his progress.

If the phone is off at 8 pm, the email goes out the next time it's online. Keep the Sunday backups: uninstalling deletes his data, and **Restore from a backup file** in the grown-ups area brings it back.

## Updates

Updates work like Spent: the release repo holds `DuggusJournal.apk` and `version.json` on `main`. When he opens the app, it checks for a newer version.

- **The first update:** a blue **Update now** card appears. He allows "Allow from this source" once, then confirms the update in Android's screen.
- **After that:** on Android 12 and later, updates install on their own when he opens the app. They never install during a trip.

**To publish:**
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run `./publish.sh <release-repo-checkout> "what's new"`.
3. Push the release repo.

The script builds without `preset.properties`. It refuses to publish if it finds an email address in the APK.

Every update must be signed with the same key (`release.jks` and `keystore.properties`). Keep them private and safe. If they're lost, the app can't update without being reinstalled.

## Trouble

- **The test email fails.** Check that the app password is the 16 letters and that 2-Step Verification is on. Then try again from camp with the **Connect email** card. If it still fails, create a new app password and send it to him.
- **Usage access is greyed out.** Some Android Go phones block it. From a computer with ADB, run:
  `adb shell appops set app.blockway.journal GET_USAGE_STATS allow`
- **The email comes late.** Check Battery: No restrictions and Autostart. The email still goes out when he next opens the app.
