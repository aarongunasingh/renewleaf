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
| 91–245 | 1.5–4.1 s | The page scrolls to the Upcoming and Charges lists and back. Content blurs under the title and tab bars. |
| 246–302 | 4.1–5.0 s | Tap on the forward arrow. Digits roll from $31.98 to $78.96 while the page curls up and away to show January. |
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
The full set, with the dark theme, is in [Theme.kt](../app/src/main/java/com/bignumbersclone/ui/Theme.kt).

| Motion | Value |
|---|---|
| Icon flights, first and last frame | Notion 1–15, Google One 11–31, Spotify 21–46, Figma 31–61, Dropbox 41–76, Netflix 61–91 |
| Digit roll | Starts on the tap. Digits follow each other by 33 ms, each sliding, blurring and fading |
| Page turn | 56 frames, 0.93 s, keyed by position every few frames in [PageCurl.kt](../app/src/main/java/com/bignumbersclone/ui/PageCurl.kt) |
| Rings during the turn | Hidden by the roll until frame 40 of 56, then drawn in front of it |

## Known differences

| Difference | Reason |
|---|---|
| Open Runde and Inter instead of SF Pro Rounded and SF Pro | Apple's fonts may only be used on Apple platforms |
| Some brand marks redrawn by hand | Not in the freely licensed icon set. Disney+ and Hulu get a coloured letter |
| Spending has an add button | The original fills this tab from a bank connection. Here transactions are typed or imported |
| Settings says "3/3 in totals", not "3/3 connected" | Nothing is connected to a bank |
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
