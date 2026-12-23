# Phase 7: trying to break it

December 2026, Android. Ordered by harm to the person typing. **Nothing here is fixed yet**: the owner reads the list first.

## Faults
| # | What goes wrong | How to see it | Evidence |
|---|---|---|---|
| 1 | **Text copied inside an incognito field is kept in the clipboard list.** It is left out at first, but the next ordinary field looks at the phone's clipboard again and keeps it. Breaks rule 2 and our privacy policy | Open a browser's incognito tab, type in the address or a form, select it and copy. Then tap a text field in any ordinary app and open the clipboard | Reproduced in a test: nothing kept during incognito, "hush" kept after an ordinary field opened. `ObboyService.onStartInputView`, `lookAtClipboard` |
| 2 | **Very long speech loses its beginning.** Above about 4,000 bytes, some 1,600 Bangla letters said without a pause, only the end is written | Dictate for well over a minute without pausing | Reproduced: 3,199 letters in, 1,639 out. `Core.put` |
| 3 | **Copied text can lie in the phone longer than the 24 hours we promise.** It is no longer shown, but it is erased only when the keyboard or the app is next opened | Copy something, do not open the keyboard for a day | Reproduced: still in the file after three days. `ClipStore.prune` |
| 4 | A tap in the word strip takes the word that is there when the finger lifts. If the strip changes in between, it is the wrong word | Type fast and tap a word at once | Read in the code (`KeyboardView.tapStrip`), not reproduced |
| 5 | Name fields that ask for a capital on every word get one only at the start | English, a "Full name" field | Read in the code (`Fields.wantsCapitals`) |

## Limits to know about
- A password copied from an app that does not mark it as secret is kept like any other text. We cannot tell. Most password managers mark it.
- The label "অভ্র" is somebody else's name. See `docs/store/RELEASE.md`.

## Promised in the SPEC, missing or partly done
| Promise | State |
|---|---|
| 5.8 Drag to resize height | A slider instead |
| 5.8 Separate sizes upright and on its side | Missing: one height for both |
| Large-key option | Partly: keys up to 130% high, letters do not grow |
| iPhone | Not started, needs a Mac |

## Checked and in order
- **Privacy:** no network permission in the final APK and bundle; no logging in the app, and the core silences its panic messages; no backup and no transfer to a new phone; password fields are never read; nothing learnt or suggested in password and incognito fields; emoji used there are not remembered.
- **Correctness:** `golden_avro_strict.tsv` 100%. `golden_casual.tsv` 94.5% first, 98.2% in the top 3 (target 85 / 95). 300 other words 79.7% / 92.0%, measured in Phase 3 (target 75 / 90).
- **Suggestions:** 95% within 0.3 ms on this computer (target 30 ms on a phone).
- **Size:** APK 10.5 MB, about 8.8 MB as Google delivers it (target 20).
- **Licences:** everything in the APK is in `docs/LICENSES.md` and on the app's licences page. No GPL.

## On virtual phones
See below, filled in from the GitHub run.

## Not measured
Speed, first opening after a restart, vibration and sound on a real low-cost phone. The phone's own speech service. TalkBack used by someone who needs it. A phone call while typing.
