# What the reference shows, and what was built from it

## Sources

| Source | Used for |
|---|---|
| Steven Zhang's video on X, 8 s, 1080×1080, 60 fps, all 480 frames extracted | The Subscriptions tab: layout, colours, all motion |
| Concept clip quoted in that post, 300 frames | Cross-check of the page turn only |
| App Store screenshots of Big Numbers 2.20 (six images) | Spending, Transactions, Settings, and the Subscriptions tab seen straight on |
| App Store description and release notes | Behaviour that no picture shows |

The video's phone is tilted, so its last frame was straightened before measuring. Sizes come from the straight-on
store screenshot and were checked against the straightened frame.

**Sound.** The spectrogram shows evenly spaced clicks, about four a second, over a few sustained low notes, fading out
from 6 s. That is a musical beat. Nothing in it looks like speech. This was judged from the picture of the sound, not by
listening.

## Timeline of the video

| Frames | Time | What happens |
|---|---|---|
| 1–91 | 0–1.5 s | Six app icons wait at the screen edges, then fly onto their dates one after another. Paid ones fade and gain a tick about 80 ms after landing. |
| 91–240 | 1.5–4.0 s | The page scrolls to the Upcoming and Charges lists and back. Content blurs under the title and tab bars. |
| 241–302 | 4.0–5.0 s | Tap on the forward arrow. Digits roll from $31.98 to $78.96 in 0.13 s while the page starts to lift, then curls up and away to show January. |
| 302–480 | 5.0–8.0 s | January, with six charges due and the "Today" button. |

## Observed, stated or inferred

**Observed** in the pictures: the two-tab bar and separate settings button; the calendar pad, its rings and under-sheets;
icon tiles, tilt, badges and ticks; list rows and the "By date" menu button; the title, total and caption of each month; the page
turn forwards; the roll of the digits; the Spending, Transactions and Settings layouts.

**Stated** in the store text: sorting by date or price; hiding charges; opening the bank transaction behind a charge;
estimated renewal dates; adding a subscription by hand; finding repeating charges; sample data; fixed or rolling
periods; dark mode; larger text; app lock.

**Inferred**, because nothing shows it:

- Turning backwards plays the same turn in reverse.
- What "By price" and the other menus look like when open.
- The add, edit, charge detail, import and account forms. They use the sheet style seen in Settings.
- Empty, error, locked and permission-refused states.
- Most dark colours. The store shows one dark screen; the rest are derived from it.
- Two charges on one day: tiles overlap, and a tap lists both.
- A charge dated today counts as still to pay until its bank transaction arrives. The video requires this: Dropbox on
  the 24th is included in the $31.98 remaining on the 24th.

## Measurements

All in dp, from the bottom of the status bar.

| Item | Value |
|---|---|
| Title centre / digits / caption centre | 22 / 73–125 / 149.6 |
| Ring tops / card top / card height | 175.6 / 185.8 / 354.5, with two under-sheets 4 and 8 lower |
| Card side margin / grid inset / grid height | 18.6 / 11 / 260 whatever the number of weeks |
| Icon tile / tilt / badge height / today circle | 31 / up to 7° / 14.4 / 32.6 |
| Rings | 13, spread evenly 35.4 from each card edge |
| List icon / row pitch / side margin | 37 / 49.2 / 23.4 |
| Tab pill / selected part / settings button | 183×60 / 90.6×52 / 60, 8.7 apart |

Light colours: background `#F0EFEB`, card `#FFFEFC`, ink `#443E36`, cents `#7D7971`, caption `#746F68`, tick `#3D8B64`.
The full set, with the dark theme, is in [Theme.kt](../app/src/main/java/io/github/aarongunasingh/renewleaf/ui/Theme.kt).

| Motion | Value |
|---|---|
| Icon flights, first and last frame | Notion 1–15, Google One 11–31, Spotify 21–46, Figma 31–61, Dropbox 41–76, Netflix 61–91 |
| Digit roll | Starts on the tap. Digits follow each other by one frame, each sliding, blurring and fading for 80 ms. An unchanged digit rolls too when its neighbour changes: the 9 in .98 to .96 |
| Page turn | 61 frames, 1.02 s. The edge rests for three frames, then lifts. Keyed by position every few frames in [PageCurl.kt](../app/src/main/java/io/github/aarongunasingh/renewleaf/ui/PageCurl.kt) |
| Rings during the turn | Hidden by the roll until frame 45 of 61, then drawn in front of it |

## Known differences

| Difference | Reason |
|---|---|
| Open Runde and Inter instead of SF Pro Rounded and SF Pro | Apple's fonts may only be used on Apple platforms |
| Some brand marks redrawn by hand | Not in the freely licensed icon set. Disney+ and Hulu get a coloured letter |
| Spending has an add button | The original fills this tab from a bank connection. Here transactions are typed or imported |
| Settings says "3/3 in totals", not "3/3 connected" | Nothing is connected to a bank |
| Dropbox and Netflix are up to about three frames off in mid-flight | Their paths are simplified curves |
| Importing asks first: "Add 5 transactions?" | An addition, so a misread bank file is caught before it is saved |
| Sample totals differ by a few dollars | They are calculated from the sample purchases, not fixed text |
| Android's own shadows, sheets and haptics | The iOS ones do not exist on Android |

## Feature checklist

| Feature | State |
|---|---|
| Month total, caption and calendar for any month | Built |
| Page turn, forwards and back, "Today" button | Built |
| Upcoming and Charges lists, sort by date or price | Built |
| Add, edit, delete, hide and restore a subscription | Built |
| Weekly, monthly, quarterly and yearly billing | Built |
| Finding repeating charges | Built, from typed or imported transactions |
| Bank transaction behind a charge | Built, for imported or typed transactions |
| Month, week and day totals with change from the period before | Built |
| Rolling or fixed periods | Built |
| Transaction list: hide, edit, delete | Built |
| Accounts: add, edit, colour, exclude from totals | Built. Reordering accounts is not |
| Sample data | Built |
| App lock | Built, using the phone's fingerprint, face or PIN |
| Dark theme, larger text, TalkBack names, currencies | Built |
| Renewal reminder the day before | Built. An addition: the original notifies about transactions |
| Connecting to a bank | Not built. Needs a paid data provider and a server |
| Notifications for new transactions | Not built. Needs the bank connection |
| Monthly Pace and AI recaps | Not built. No picture of them, and recaps need a server |
| Home-screen widgets, Siri, purchases | Not built |

## Compared with the reference

| Picture | Shows |
|---|---|
| [calendar.jpg](comparison/calendar.jpg) | The Subscriptions tab beside the last video frame and the store picture |
| [other-screens.jpg](comparison/other-screens.jpg) | Spending, Transactions, Settings and dark mode beside the store pictures |
| [page-turn.jpg](comparison/page-turn.jpg) | Eight moments of the page turn |
| [icons-landing.jpg](comparison/icons-landing.jpg) | Six moments of the icons landing |

In the two motion pictures the app ran 5 to 12 times slower, so that single moments could be captured. Each is paired with
the video frame showing the same stage. The times belong to the video.

## What was checked

| Check | Result |
|---|---|
| Automated tests, 27 December 2026 | 61 passed, none failed or skipped |
| Android lint | 0 errors, 9 warnings: newer library versions and style notes |
| By hand on an Android 15 emulator | Adding, editing, deleting and hiding; both animations; a bank file import with a real file picker; a 9:00 reminder; app lock with a PIN; a half-filled form after Android closed the app; upgrade from database version 1 with data; dark mode; animations off; text at 1.5 and 2 times; landscape with buttons at the side |
| Idle use, release build | No frames drawn while nothing changes |
| Start time, release build | 1.5 to 3 s from closed on this emulator, which is slow. Not representative of a phone |

**Not checked:** a real phone; smoothness at 60 frames a second, which this emulator cannot show; TalkBack by ear, since only
the names and order it reads were tested; fingerprint and face unlock, since only the PIN was.
