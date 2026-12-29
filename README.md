# Renewleaf

A wall calendar of subscription renewals for Android, with a page that turns, and spending totals for the month, week
and day. Everything stays on the phone. There is no account and no server.

Renewleaf is a native Android rebuild of the iOS app Big Numbers. It is independent, and not connected to that app or its
makers.

| | | | |
|---|---|---|---|
| ![Subscriptions](docs/screenshots/subscriptions.jpg) | ![Next month](docs/screenshots/subscriptions-next-month.jpg) | ![Spending](docs/screenshots/spending.jpg) | ![Dark](docs/screenshots/subscriptions-dark.jpg) |

All screens are in [docs/screenshots](docs/screenshots), and pictures beside the original in [docs/comparison](docs/comparison).
What was measured from the reference, what had to be inferred, and what differs is in [docs/ANALYSIS.md](docs/ANALYSIS.md).

## Build and run

Needs JDK 21 and the Android SDK with platform 37. Android Studio installs both. Point `local.properties` at the SDK
(`sdk.dir=…`) or set `ANDROID_HOME`.

```powershell
./gradlew :app:installDebug
```

Works on Android 12 (API 31) and later.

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
2. Copy `keystore.properties.example` to `keystore.properties` and fill it in. Git ignores both files.
3. Run `./gradlew :app:bundleRelease` for Google Play, or `:app:assembleRelease` for an APK.

Without step 2 the release APK builds but is unsigned, so phones refuse to install it.

**Before publishing,** check each company's rules for showing its logo. Remove `docs/comparison`, which contains pictures
from the original, and take it out of the git history too.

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

## Licences

Fonts: Open Runde and Inter, SIL Open Font License. Most brand marks: Simple Icons, CC0. The texts are in
`docs/licenses` and in the app under Settings.
