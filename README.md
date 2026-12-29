<p align="center"><img src="docs/icon.svg" width="112" alt="Renewleaf icon: a calendar page whose turning corner is a leaf"></p>
<h1 align="center">Renewleaf</h1>
<p align="center">A wall calendar for your subscriptions, on Android. Private, offline and free.</p>
<p align="center"><a href="https://github.com/aarongunasingh/renewleaf/releases/latest"><b>Download the APK</b></a> · <a href="#what-it-does">What it does</a> · <a href="#build-and-run">Build it</a> · <a href="#license">MIT license</a></p>

Renewleaf shows when each subscription renews on a ring-bound calendar, and what is left to pay this month. Change the month
and the page turns. A second screen totals your spending for the month, week and day. Everything stays on the phone. There is
no account and no server, and the app has no internet permission.

| | | | |
|---|---|---|---|
| ![Subscriptions](docs/screenshots/subscriptions.jpg) | ![Next month](docs/screenshots/subscriptions-next-month.jpg) | ![Spending](docs/screenshots/spending.jpg) | ![Dark](docs/screenshots/subscriptions-dark.jpg) |
| ![Add a subscription](docs/screenshots/add-subscription.jpg) | ![One charge](docs/screenshots/charge.jpg) | ![Import from a bank file](docs/screenshots/import-confirm.jpg) | ![Settings](docs/screenshots/settings.jpg) |

All screens are in [docs/screenshots](docs/screenshots).

## What it does

**Subscriptions**
- A calendar with each renewal on its date, and the total left to pay or due that month
- Weekly, monthly, quarterly and yearly billing
- Upcoming and past charges, sorted by date or price
- A reminder the day before a renewal
- Hide a subscription and bring it back later

**Spending**
- Totals for the month, week and day, with the change from the period before
- Rolling periods (last 30 days) or fixed ones (this month)
- Transactions typed in or imported from your bank's CSV file
- Repeating charges found in your transactions, ready to add as subscriptions
- Accounts, each counted in the totals or left out

**Everywhere**
- App lock with your fingerprint, face or PIN
- Light and dark themes, larger text, and names for screen readers
- 14 currencies, shown as a symbol. Amounts are not converted

It does not connect to your bank. That would need a server and a paid data provider.

## Install

1. On your phone, download the APK from the [latest release](https://github.com/aarongunasingh/renewleaf/releases/latest).
2. Open it. Android asks once whether your browser may install apps.
3. Open Renewleaf and add a subscription, or tap **Try sample data** to look around first.

Needs Android 12 or later. It is not on Google Play, so new versions have to be installed by hand.

### Importing from your bank

Download your transactions as a CSV file from your bank's website, then choose **Import from a bank file**. The file is read on
the phone and is not uploaded. Files separated by commas, semicolons or tabs work. Before anything is saved, a summary shows
the dates, the total and the largest amount, so you can catch a misread file. Importing the same file twice adds nothing.

## Build and run

Needs JDK 21 and the Android SDK with platform 37. Android Studio installs both. Point `local.properties` at the SDK
(`sdk.dir=…`) or set `ANDROID_HOME`.

```powershell
./gradlew :app:installDebug
```

### Debug extras

Debug builds accept two launch options, used to compare screens with the reference:

```powershell
adb shell am start -S -n io.github.aarongunasingh.renewleaf/.MainActivity --es today 2026-12-24 --es seed video
```

`-S` restarts the app, which only reads the options when it starts. `today` pins the date. `seed` **replaces all data** with `video`, `store` or `empty`. Release builds ignore both.

## Test

```powershell
./gradlew :app:testDebugUnitTest :app:lintDebug
```

The 61 tests need no phone. They cover billing dates, totals, matching, CSV import, the database and its upgrade,
reminders, app lock, and the real screens: adding a subscription, turning pages, quick taps, control names and sizes. Five screens are compared with the
approved pictures in `app/src/test/screens`. After an intended change, delete a picture and run the tests to record it
again. The pictures are drawn by Robolectric, which leaves out the blur under the bars.

## Release

1. Create a key with `keytool -genkeypair -v -keystore release.jks -alias renewleaf -keyalg RSA -keysize 4096 -validity 10000`.
   Keep it and its password safe: Android only accepts an update signed with the same key.
2. Copy `keystore.properties.example` to `keystore.properties` and fill it in. Git ignores both files.
3. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
4. Run `./gradlew :app:assembleRelease` for an APK, or `:app:bundleRelease` for Google Play.

Without step 2 the release APK builds but is unsigned, so phones refuse to install it.

## How it is put together

| Folder | Holds |
|---|---|
| `domain` | Billing dates, totals, matching, CSV reading. Plain Kotlin, no Android |
| `data` | Room database, settings, sample data |
| `notify` | The daily reminder |
| `ui` | Compose screens. `Theme.kt` has every colour and text style, `Components.kt` the shared controls |
| `MainViewModel` | The one place the screens read from and write to |

Decisions worth knowing:

- **No server.** Nothing in the reference needs one except bank connection, which also needs a paid data provider.
- **Renewals are calculated, never stored.** Each comes from the first charge date, so a plan billed on the 31st returns
  to the 31st after February.
- **Money is whole cents**, never fractions.
- **The page turn is drawn by hand**, by recording the page as a picture and bending strips of it. No library does this
  curl, and its timing follows the video frame by frame.
- **One view model, no dependency-injection library.** The app has two screens and four tables.
- **Importing a file twice is safe.** Each row gets a key, and rows already present, or deleted since, are skipped. A summary
  is shown before anything is saved.
- **Database changes:** raise `version` in `Database.kt` and add a Room migration, as was done for version 2. Past
  versions are in `app/schemas`.
  There is no fallback that wipes data.

## Privacy

The app has no internet permission. Backups go to Google only when end-to-end encrypted. App lock uses the phone's own
fingerprint, face or PIN. It also blacks out screenshots and the recent-apps view, and keeps names and prices out of
reminders.

## Limits

- Text on the two main screens grows to 1.5 times normal size. Past that the calendar no longer fits. Forms and dialogs
  follow the phone's setting up to 2 times.
- Some small grey text is about 3.7:1 contrast, as in the original. Raising the contrast in Android 14 or later darkens it.
- Interface text is in English. Month and weekday names follow the phone's language.
- Reminders arrive at about 9:00. Android may delay them to save battery.

## Contributing

Issues and pull requests are welcome. Run the tests and lint before opening one. If you change how a screen looks, record its
picture again as described under [Test](#test).

## Credits

Renewleaf is a native Android rebuild of the iOS app Big Numbers. It is independent, and not connected to that app or its
makers. What was measured from the original, what had to be guessed and what differs is in [docs/ANALYSIS.md](docs/ANALYSIS.md).

Fonts: [Open Runde](docs/licenses/OpenRunde-OFL.txt) and [Inter](docs/licenses/Inter-OFL.txt), SIL Open Font License. Most brand
marks: [Simple Icons](docs/licenses/SimpleIcons-CC0.md), CC0. The texts are also in the app under Settings.

Company names and logos belong to their owners. They appear only so you can recognise a subscription, and do not mean that any
company supports this app.

## License

The code is under the [MIT License](LICENSE). The fonts and brand marks keep their own terms, listed above.
