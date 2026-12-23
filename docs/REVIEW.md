# Phase 7: trying to break it

December 2026, Android. Ordered by harm to the person typing. The owner read the list first, and then asked for all five to be fixed. **All five are fixed.** Each has a test that failed before its fix.

## Faults
| # | What went wrong | How to see it in the build before | Now | Test |
|---|---|---|---|---|
| 1 | **Text copied inside an incognito field was kept in the clipboard list.** It was left out at first, but the next ordinary field looked at the phone's clipboard again and kept it. Broke rule 2 and our privacy policy | Type in a browser's incognito tab, select it and copy. Tap a text field in an ordinary app and open the clipboard | It is remembered as "never this one", without its text being read. Also with the keyboard put away, and also if the list is turned on only later | `PromisesTest`, the first four |
| 2 | **Very long speech lost its beginning.** Above some 1,600 Bangla letters said without a pause, only the end was written: 3,199 in, 1,639 out | Dictate for well over a minute without pausing | Written whole, tested with 80,000 letters | `PromisesTest.longSpeechIsWrittenWhole`, and `long_speech_comes_back_whole` in the core |
| 3 | **Copied text could lie in the phone longer than the 24 hours we promise.** It was no longer shown, but erased only when the keyboard or the app was next opened | Copy something, do not open the keyboard for a day | The phone wakes the app when the oldest text is a day old, and it is erased from the disk. See the limits | `PromisesTest.aDayLater…`, `alsoAfterARestart` |
| 4 | A tap in the word strip took the word that was there when the finger lifted. If the strip changed in between, it was the wrong word, or even a tool | Type fast and tap a word at once | The word that was touched goes in, wherever it is now. If it is gone, nothing happens. Sliding off takes the tap back | `KeyboardTest.aTapInTheStrip…` |
| 5 | Name fields that ask for a capital on every word got none at all (the first version of this list said "only at the start"). The same for codes, all in capitals | English, a "Full name" field | Capitals where the field asks for them, typed or spoken. The rule is in the core | `KeyboardTest.capitalsWhere…`, and two in the core |

## Limits to know about
- A password copied from an app that does not mark it as secret is kept like any other text. We cannot tell. Most password managers mark it.
- What is copied from a *page* in an incognito tab, not from a field, looks to a keyboard like any other copy, and is kept for 24 hours.
- Erasing after 24 hours may come up to an hour late, or when the phone next wakes. If the phone was restarted, it comes when Obboy next starts. For someone who has gone back to another keyboard and restarted the phone, that is when they next open the app. A permission to start with the phone would close this gap; we chose not to ask for one.
- The label "অভ্র" is somebody else's name. The owner has decided that it stays. See `docs/store/RELEASE.md`.

## Promised in the SPEC, and missing at the review
| Promise | State |
|---|---|
| 5.8 Drag to resize height | **Done since the review.** ↕ in the strip, then drag, or tap − and + |
| 5.8 Separate sizes upright and on its side | **Done since the review** |
| Large-key option | **Done since the review.** Keys up to 130% high, and "Larger letters" |
| iPhone | Not started, needs a Mac |

## Checked and in order
- **Privacy:** no network permission in the final APK and bundle; no logging in the app, and the core silences its panic messages; no backup and no transfer to a new phone; password fields are never read; nothing learnt or suggested in password and incognito fields; emoji used there are not remembered.
- **Correctness:** `golden_avro_strict.tsv` 100%. `golden_casual.tsv` 94.5% first, 98.2% in the top 3 (target 85 / 95). 300 other words 79.7% / 92.0%, measured in Phase 3 (target 75 / 90).
- **Suggestions:** 95% within 0.3 ms on this computer (target 30 ms on a phone).
- **Size:** APK 10.5 MB, about 8.8 MB as Google delivers it (target 20).
- **Licences:** everything in the APK is in `docs/LICENSES.md` and on the app's licences page. No GPL.

## On virtual phones
A small phone with Android 11 (Nexus 4) and a large one with Android 16 (Pixel 7 Pro), on GitHub's computers, with the debug build. They tell whether something breaks, and only roughly how fast it is.

| On December 23 | Small, Android 11 | Large, Android 16 |
|---|---|---|
| The 9 typing tests | pass | pass |
| 10,000 random touches, turning the phone and changing light and dark in between | still types | still types |
| A learnt word after an update and a restart | still there | still there |
| Keyboard shown again, worst of 8 | 29 ms | 92 ms |
| Memory with the app's page and emoji open, all / own, in a build like the release | 88 / 61 MB | 55 / 39 MB |

**Touch to letter: not known yet.** The first runs said 28 to 47 ms for half the keys and up to 200 ms for the slowest, but they counted from the press, with the test tool's own waiting in between, while a letter comes when the finger lifts. The next run counts from there. Our own parts of a key press, in a build like the release, half / 95%:

| | Small, Android 11 | Large, Android 16 |
|---|---|---|
| Finding the key | 0.1 / 0.1 ms | 0.2 / 0.4 ms |
| The core | 0.04 / 0.05 ms | 0.07 / 0.1 ms |
| The strip | 0.04 / 0.1 ms | 0.07 / 0.1 ms |
| Drawing (recording it, not the graphics chip's part) | 0.3 / 0.4 ms | 0.5 / 1.4 ms |

**Open:** right after the test runner has stopped the app by force, the first tap in a field often does not open the keyboard, even after 15 seconds; the second does within half a second. The typing tests never needed a second tap. The next run taps once after a real update and after a restart, without the test runner, to see whether a person would meet this.

## Not measured
Speed, first opening after a restart, vibration and sound on a real low-cost phone. The phone's own speech service. TalkBack used by someone who needs it. A phone call while typing.
