# Blockway: setting it up on his phone

Blockway is a study journal that plays like a game. It runs only on his phone. The only place it connects to is Gmail, to send the daily email to the two parent addresses you enter. There are no accounts, no ads, and no analytics.

Setup takes about 20 minutes. Do it with the phone in your hands, before you give it to him.

## 1. Make a Gmail account just for Blockway (on your own phone or computer)

The app sends its email from its own Gmail account, so it never needs your password.

1. Create a new Gmail account, for example `yourson.blockway@gmail.com`.
2. In that account, turn on **2-Step Verification**: Google Account, then Security.
3. Go to **myaccount.google.com/apppasswords**. Create an app password named "Blockway". Google shows 16 letters. Keep them for step 4.

If the app-password page says it isn't available, 2-Step Verification is not on yet.

## 2. Install the app (Redmi A1)

1. Copy `Blockway.apk` to the phone. You can send it on WhatsApp to yourself or use a USB cable.
2. Tap the file. If the phone asks, allow **Install unknown apps** for that app (Files, Chrome or WhatsApp).
3. Google Play Protect may say it doesn't recognise the app. Tap **More details**, then **Install anyway**. It is flagged only because it isn't from the Play Store.
4. After it installs, you can turn **Install unknown apps** back off.

## 3. First run

1. Open Blockway. Tap through the welcome. Type his first name.
2. Read **"The deal with Mum and Dad"** together. It tells him exactly what you will see in the email: everything he writes, his ratings, homework and screen time. Nothing in the app is private, and he should know that from day one.
3. Set a 4-digit **grown-ups PIN**. He must not know it.

The app then opens the **Grown-ups area**.

## 4. Grown-ups area

1. Enter both parent email addresses.
2. Enter the Blockway Gmail address and the 16-letter app password (spaces don't matter).
3. Set **Email time** (default 8:00 pm) and the **Daily screen-time target** (default 2 h). Tap **Save**.
4. Tap **Send a test email**. Check that it arrives in both inboxes, and look in Spam the first time. If it went to Spam, mark it "Not spam".

## 5. Turn on screen time

1. In the setup checklist, tap **Open Usage access settings**. Android opens the "Usage access" list. Find **Blockway** and switch it on.
2. If the switch is greyed out or missing (some Android Go phones hide it), use a computer with ADB:
   ```
   adb shell appops set app.blockway.journal GET_USAGE_STATS allow
   ```
3. Back in the app, the checklist should show a tick.

## 6. Let it run at 8 pm (very important on Xiaomi phones)

Xiaomi's battery saver can stop apps from waking up. If you skip this, the email may only go out when he next opens the app.

1. In the checklist, tap **Battery settings (let Blockway run at 8 pm)**. Choose **No restrictions** for Blockway.
2. In Settings, then Apps, then Manage apps, then Blockway, turn on **Autostart**.
3. Optional: open recent apps, long-press Blockway and tap the lock icon.

## How it works for him

- **Camp** shows his five companions, one per subject. Each grows as he studies that subject. They never get sad or lose levels if he misses a day.
- **Trips** are focused study timers of 10, 15 or 20 minutes. If he leaves the app during a trip, it pauses. Turning the screen off does not pause it.
- After a trip comes the **crafting table**. First he writes what he remembers, without looking at the book. Then he rates how well he understands it, from "Lost in the cave" to "Master builder". **Every rating earns the same ore**, so there's no reason to fake it.
- Topics rated low come back as **recall quests**: 1 day later for "Lost in the cave", 2 days, 3 days, or 7 days for "Master builder". Remembering it later is what makes it stick.
- He can earn at most **8 ore a day**, so he can't grind the game instead of resting. You can send a **boost** (+2 ore with a message) from the grown-ups area at any time.
- **Journal**: mood, the coolest thing he learned, the hardest part, and what pulled him off track.
- **Screen time** shows his own phone use against the target you agreed (2 hours by default). It's for him to see. It doesn't block anything.

## The daily email

Every evening both parents get one email with:

- the trips: subject, topic, minutes, what he wrote, and his rating;
- a highlighted box for anything rated "Lost in the cave", so you know where to help;
- homework, the journal entry, and screen time by app;
- a weekly summary on Sundays, plus a backup file of all his data.

If the phone was off at 8 pm, the email goes out the next time the phone has internet.

**Keep the Sunday backup emails.** Uninstalling the app or clearing its data deletes everything on the phone. To restore, use **Restore from a backup file** in the grown-ups area and pick the `.json` file.

## Updates

Updates work the same way as Spent: the release repo holds `Blockway.apk` and `version.json`. When he opens Blockway, it checks for a newer version:

- **The first update:** he taps **Update now** on the blue card at camp. He allows "Allow from this source" for Blockway once, then taps Update on the screen Android shows.
- **After that:** on Android 12, updates usually install by themselves when he opens the app. They never install during a mining trip.

To publish an update, run `./publish.sh <release-repo-checkout> "what's new"`. Raise `versionCode` first. The public APK is built without the family settings file, so no email address or PIN goes into the public repo. Settings already on his phone stay through updates.

Every update must be signed with the same key (`release.jks` and `keystore.properties`). Keep both files safe and private. If they are lost, the app can't update and must be reinstalled, which deletes his data unless you restore a backup.

## Privacy

- His data stays in one file inside the app. Android backup and cloud copy are turned off.
- The app connects to two places only, both encrypted: `smtp.gmail.com` to send the email, and the family's GitHub release repo to download updates. The update check reads two files and uploads nothing.
- The Gmail app password is stored encrypted with the phone's hardware keystore.
- The grown-ups PIN is stored only as a salted hash.
