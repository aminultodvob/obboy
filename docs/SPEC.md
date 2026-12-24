# Obboy: product and technical spec

## 1. What we are building
A keyboard that a Ridmik, Avro or Probhat user can switch to without relearning anything, and that then feels better under the thumb.

**Users, in priority order**
1. People who type Bangla with English letters, loosely: `amra`, `apni`, `taka`.
2. Trained Avro desktop users who expect exact Avro rules.
3. Probhat users who type from muscle memory.
4. Everyone above, switching to English many times a day.

Many use low-cost Android phones with 2 to 3 GB of RAM, one hand, on a bus, in sunlight.

**Success means**
- A new user types a correct Bangla sentence within 60 seconds of installing.
- An Avro or Probhat user's existing habits all work on day one.
- The keyboard never lags, never crashes and never loses text.

## 2. Scope
| Version 1 | Later | Not doing |
|---|---|---|
| Phonetic (Avro rules), Probhat, English QWERTY | National (Jatiyo) layout, after a rights check | Bijoy, UniBijoy |
| Suggestions, autocorrect, on-device learning | Swipe typing | Ads |
| Numbers, symbols, emoji with search | Translation | Accounts and login |
| Faces made of signs, GIFs, stickers (Android) | | Cloud sync of typed words |
| Clipboard with pictures, screenshots at one tap, voice typing (Android) | | |
| Themes, height, one-handed mode | Theme store, tablet split | Any typing analytics |
| Onboarding, practice screen, settings | Other languages | |

## 3. Architecture
- **One Rust core** used by both apps through a small C interface: thin JNI on Android, a C header for Swift. No Flutter, React Native or web view in the keyboard itself: iOS keyboard extensions are killed when they use too much memory, and Android needs a fast first frame.
- **The core is a state machine.** Input: key event, cursor moved, field changed, candidate picked. Output: composing text, commit text, characters to delete, candidates, key hints. Same input always gives the same output, so it can be tested without a phone.
- **Android:** Kotlin, `InputMethodService`, a custom-drawn key view with its own multi-touch handling. Compose is fine for the settings app.
- **iOS:** Swift, `UIInputViewController`, UIKit keys. SwiftUI is fine for the settings app.
- **Dictionaries** are compact, read-only, memory-mapped files. User words sit in a separate small on-device store.

**Open source to evaluate first, before writing our own**
- `gulshan/okkhor`: Rust, MIT, no dependencies. Avro parser with a keystroke editor. Likely base.
- `OpenBangla/riti`: Rust, MPL-2.0. Has a Bangla dictionary (about 159,000 entries, অব্যয় included, no frequencies), Avro autocorrect list, suffix list and a Probhat file.
- `OpenBangla/rupantor-rs`: Rust, MPL-2.0. Second Avro parser, good for cross-checking.

MPL-2.0 files we modify must stay public under MPL. Keep them in their own folder.

## 4. Typing behaviour

### 4.1 Phonetic (Avro rules)
Two modes, chosen by the user:
- **Smart** (default): the best dictionary word is highlighted; the strict result is always offered too.
- **Classic**: space commits the exact Avro result, like Avro on a computer. Suggestions are only offered.

Strict rules give correct results only if you spell carefully. This is the main problem to solve:

| Typed | Strict Avro | User wants |
|---|---|---|
| `amra` | আম্রা | আমরা |
| `apni` | আপ্নি | আপনি |
| `taka` | তাকা | টাকা |
| `obboy` | অব্বয় | অব্যয় |
| `porikkha` | পরিক্ষা | পরীক্ষা |

Requirements:
- While typing, show the word as composing (underlined) text, updated on every key.
- Suggestion strip: highlighted best word first, then alternatives, always including the strict result and the Latin text as typed, so `ok` or `facebook` is one tap away.
- Loose matching must handle: s/sh/S, t/T, d/D, n/N, r/R, i/I, u/U, v/bh, c/ch/chh, j/z, missing or extra `o`, doubled letters for conjuncts, and consonants joined by strict rules that should not join.
- Rank by spelling distance, word frequency, the previous word, and the user's own history.
- Autocorrect only when clearly confident. Backspace immediately after an autocorrect restores what was typed.
- Bangla suffixes work on known words (-টা, -টি, -গুলো, -কে, -র, -এর, -তে, -দের, -ও, -ই).
- Tapping back into a finished word offers suggestions for it.

### 4.2 Probhat (fixed layout)
Each key writes its character directly. Letters below agree in two independent sources (76 letter, digit and punctuation positions compared, no differences).

| Key | Normal | Shift | | Key | Normal | Shift | | Key | Normal | Shift |
|---|---|---|---|---|---|---|---|---|---|---|
| q | দ | ধ | | a | া | অ | | z | য় | য |
| w | ূ | ঊ | | s | স | ষ | | x | শ | ঢ় |
| e | ী | ঈ | | d | ড | ঢ | | c | চ | ছ |
| r | র | ড় | | f | ত | থ | | v | আ | ঋ |
| t | ট | ঠ | | g | গ | ঘ | | b | ব | ভ |
| y | এ | ঐ | | h | হ | ঃ | | n | ন | ণ |
| u | ু | উ | | j | জ | ঝ | | m | ম | ঙ |
| i | ি | ই | | k | ক | খ | | , | , | ৃ |
| o | ও | ঔ | | l | ল | ং | | . | । | ঁ |
| p | প | ফ | | [ | ে | ৈ | | / | ্ | ? |
| & | ঞ | | | ] | ো | ৌ | | * | ৎ | |

`\` is ZWNJ and `` ` `` is ZWJ. A phone has fewer keys than a computer, so the vowel signs on `[` `]`, hasanta on `/`, and ঞ ৎ ৃ ঁ must all be visible or one gesture away. Keep the letter positions exactly. On the phone (owner's decision, December 2026) the rows are `q`…`p` ে ো, then `a`…`l`, then `z`…`m` ৃ ্, with ঁ as the second sign of ্ and ঞ as the second sign of ৃ. Signs are drawn alone, without a dotted circle.

### 4.3 English
QWERTY, auto-capitals, autocorrect, double-space full stop, suggestions. Same quality bar as Bangla.

### 4.4 Shared rules
- Sliding along the space bar goes round Avro, Probhat and English, one step either way (owner's decision, December 2026). Holding it moves the cursor, see 5.4. A setting adds a language key beside it, off by default: a tap goes to the next layout, and holding it lists every layout and the settings. The space bar shows the current layout.
- Backspace in composing text removes the last typed Latin letter. In finished Bangla text it removes one code point, but never leaves an invisible joiner behind.
- Digits follow the layout, with a setting for Bangla or English digits everywhere. Decimals stay decimals: `15.5` gives ১৫.৫, not ১৫।৫. Times stay times: `10:30` gives ১০:৩০, not ১০ঃ৩০.
- Output uses U+09DF য়, U+09DC ড়, U+09DD ঢ়, as in the golden file. Normalise only when looking up words.
- Number, phone and password fields get the right layout automatically, and never Bangla in a password. A field that asks for a number may take a name too, so the number pad always leads to the person's own letters and back; only a PIN has numbers alone (owner's decision, December 2026). Address bars and other URL fields keep the person's own layout, because people search there; e-mail fields begin in English and can be changed for that field (owner's decision, December 2026). English is never corrected in either, and nothing typed in them is learnt.
- Autocorrect can be turned on and off with one tap in the strip, and in the settings (owner's decision, December 2026).
- Enter shows the field's real action: send, search, next, new line.

## 5. Touch and interaction
The parts that should make people say it feels better:

1. **Flick up for the second letter.** Flick up on `t` gives `T` (ট in phonetic, ঠ in Probhat). This removes most trips to Shift, the slowest part of Avro on a phone. Normal Shift still works.
2. **Living keys.** In phonetic mode each key shows a small Bangla hint of what it will produce next. After `k`, the `h` key hints খ. Labels never move or resize. **Off by default** (owner's decision, December 2026): the corner of each key shows the symbol that holding it types. A setting turns the hints on.
3. **Forgiving targets.** Key hit areas grow invisibly toward the likely next letter. Drawn keys never change.
4. **Cursor trackpad.** Hold the space bar, then slide (owner's decision, December 2026; a quick slide still changes the layout). Move the cursor by whole Bangla clusters, never into the middle of a conjunct.
5. **Backspace slide.** Slide left to select words to delete, slide back to undo before releasing.
6. **Conjunct helper.** Long-press a consonant to see its common conjuncts (ক: ক্ষ ক্ত ক্র ক্ল).
7. **Real two-thumb typing.** Pressing the next key before releasing the last commits both, in order.
8. **Fit any hand.** Drag to resize height, left or right one-handed mode, optional number row, separate portrait and landscape sizes.
9. **Feedback.** Short, crisp haptic and optional quiet sound, both adjustable, both off if the system says so.

Gestures must never make plain tapping slower or less accurate. If they conflict, tapping wins.

**Look:** calm and high contrast, readable in sunlight, light and dark following the system. Choose a Bangla font whose conjuncts stay clear at key-hint size, with an open licence. Its own identity, not a copy of Gboard or Ridmik.

**Themes** (owner's decision, December 2026): all free, changed from the keyboard itself or in the app, and optionally light and dark with the phone. Calm and minimal, drawn scenes, light and glass, plain colours, and a theme maker with the person's own colours or photo. A switch takes the boxes off the keys in any theme. Every theme meets the contrast rule below, and a test measures it.

**Voice typing** (owner's decision, December 2026, Android): a microphone in the strip. The keys stay in sight and the words appear in the field as they are heard. It uses the phone's own speech service, on the phone where the language is installed, and the app says before asking for the microphone that this service may use the internet. The app itself never gets the internet permission. Never in password, incognito or number fields.

**Pictures** (owner's request, December 2026, Android): the smile key leads to four pages, emoji, GIFs, stickers and faces made of signs, each beginning with those used last. GIFs and stickers carry Bangla words, the person's own too, and are made on the phone; more can be brought from the phone's gallery. There is no search on the internet, because the app does not have that permission. A picture or text just copied, and a new screenshot, wait above the keys for one tap. The app asks for no permission to see photos: the person shows it the folder of screenshots once, and it sees nothing else. Never in password, incognito or number fields.

**Tools** (owner's request, December 2026, Android): the four squares in the strip open one page with every tool. One of them is a page to move the cursor, mark, copy, cut and paste. In one-handed use three buttons stand beside the keys: full width, other side, height.

**Every screen** (owner's request, December 2026): from a narrow phone to a tablet, upright and on its side, with small and large letters. No key is out of sight, no word is cut, and there is always room left to see what is written. A test looks at every page on every size.

**Accessibility:** TalkBack and VoiceOver read each key's Bangla name, large-key option, contrast of at least 4.5:1 for labels, reduce-motion respected.

## 6. First run
1. Steps to turn the keyboard on, showing live whether each step is done.
2. "How do you type now?" Ridmik or phonetic, Avro on a computer, Probhat, or new to Bangla typing. This picks layout, Smart or Classic, and settings.
3. A practice line to type at once, with hints. The first word is অব্যয়.

The app is in Bangla and English. The practice screen stays available, with short lessons for Probhat and for Avro spellings.

## 7. Quality targets
Our own targets. Measure in release builds on a real low-cost phone, and report the numbers.

| Measure | Target |
|---|---|
| Touch to character, 95th percentile | 16 ms or less |
| Suggestions after a key, 95th percentile | 30 ms or less, off the main thread |
| Keyboard visible, warm / cold | 100 ms / 400 ms |
| iOS keyboard memory on a device | 30 MB or less |
| Android download size | 20 MB or less |
| `golden_avro_strict.tsv` | 100% |
| `golden_casual.tsv`, right word first / in top 3 | 85% / 95% |
| Same measure on a separate list the engine was not tuned on | 75% / 90% |

Apple does not publish the memory limit, and developers report anything from about 30 to 60 MB. Hence 30.

## 8. Platform facts (checked December 2026, verify again before release)
- Google Play: new apps must target Android 16 (API 36), and apps with native code must support 16 KB memory pages. Our Rust library is native code, so this applies.
- iOS without Full Access: no network, no microphone, read-only access to the app's shared folder, its own private folder for storage. So settings written by the app can be read, and learned words can be stored, without Full Access.
- App Store guideline 4.4.1: must offer a way to the next keyboard, work without Full Access and without network, and not open other apps except Settings.
- iOS always shows its own keyboard for passwords. That is normal.
- Bijoy's layout is claimed under copyright, and Avro removed UniBijoy after a complaint in 2010. The current national layout has been reported as very close to Bijoy, so it also needs a rights check.
