# Progress

## Phase 0: plan, setup. Done
Plan approved, repository laid out, `./check.sh` runs every check, GitHub Actions runs it on every push.
Not done: anything for iOS (no Mac).

## Phase 1: the core. Done
Strict Avro (186 of 186), Probhat, English, the state machine, a command-line tool to try it.
One key press takes under 0.001 ms at the 95th percentile. That was measured on the build machine, not on a phone.

## Phase 2: the Android keyboard. Done, waiting for a day of real use
Phonetic, Probhat, English, symbols, number pad (with a way to letters and back), email and web address layouts. Two symbol pages, key for key as the owner asked (`SymbolsTest`). Number row, symbols on hold, flick,
emoji (Emoji 18) with tabs, recents, skin tones and Bangla or English search,
a clipboard that keeps 24 hours, 36 themes (eight of them calm and minimal) with a gallery and a theme maker (own colours or photo), boxes on or off,
shift and shift lock, two-thumb typing, backspace repeat, light and dark, rotation, the correct Enter key.

**Tested** on virtual phones by GitHub Actions: Android 8 (the oldest the app is made for), 11 and 16, small and large.
They type, slide, rotate, search emoji, paste, and send pictures and screenshots to another app, through the real keyboard.

**Not tested:** a real phone, and WhatsApp, Messenger, Chrome and Gmail. The virtual phones have none of them signed in.
Speed on a phone is not measured either.

### Try by hand
1. Open Obboy, do both steps, and see each one get a tick.
2. In the practice line type `amar sOnar bangla`. Expect আমার সোনার বাংলা.
3. Flick up on `t`, then type `aka`. Expect টাকা.
4. In WhatsApp type a long sentence fast with two thumbs. No letter should be lost or swapped.
5. In WhatsApp tap into the middle of a word, type and delete there. Nothing else should change.
6. Slide the space bar right, type `ok`, slide left, carry on in Bangla. Slide left again for Probhat.
7. In Chrome's address bar type `amra` in Avro, then slide the space bar to English and type a web address (`/` and `-` are on the bottom row).
8. In Gmail fill in To, Subject and the message. Enter should say next, next, new line.
9. Open a password field. No underline, and the strip stays empty.
10. Hold the space bar, then slide: the cursor moves by whole letters. In the app, turn on the extra language key, change the height, and see the preview follow. Hold the new key and choose প্রভাত. Type a sentence, turn the phone on its side and back, switch dark mode on.

Also worth a try: tap the smile, hold 👋 for skin tones, tap search and type `hasi`.
Tap the palette above the keys and try each theme. Tap + there to make your own, once with a photo of yours. Turn "Boxes around the letters" off and on.
Copy something in WhatsApp, open the keyboard and tap the text offered above the keys.

## Phase 3: words and suggestions. Done for Android, waiting for a day of real use
- 194,571 Bangla and 124,730 English words with how common they are and what follows what.
- Loose spelling (`amra`, `taka`, `porikkha`), endings on known words, the word before, the next word before anything is typed.
- Smart (default) and Classic, a switch in the app. The exact Avro result and the typed letters are offered too. The A in the strip turns it on and off.
- English: spelling, apostrophes and capitals are put right only when it is clear.
- Backspace right after a correction brings back what was typed.
- Learns this person's words on the phone. They can be forgotten in the app. Never in password, incognito, number, email or address fields, or where an app asks for no suggestions. There Avro and Probhat still get their words, since loose spelling needs them, but nothing is learnt.
- An "Open source licences" page.

| Measured on the build machine | Target | Result |
|---|---|---|
| `golden_casual.tsv`, right word first / in the first three | 85% / 95% | 94.5% / 98.2% |
| 300 other words, never tuned on | 75% / 90% | 81.3% / 92.0% |
| Time for suggestions, 95th percentile | 30 ms on a phone | 0.35 ms here. **Not measured on a phone** |

The 300 words are spellings that at least two people gave in Google's Dakshina list, for words seen at least 10 times
in everyday sentences. Costs were chosen on a different part of that list. The first run on the 300 gave 79.3% / 87.7%;
the rules added after it came from the other part. Later the rule about words spelt exactly (decision 102) brought 79.7% to 81.3%.

Not done: joining the parts of a word when the cursor is inside it, two-word context, Bangla autocorrect in Probhat (it only offers).

### Try by hand
1. Type `amra apni taka obboy`. Expect আমরা আপনি টাকা অব্যয়.
2. Type `amra`, space, then Backspace once: আম্রা comes back, and stays if you press space.
3. In English type `teh`, `dont`, `i`. Expect the, don't, I.
4. Type a name three times with capitals (`jhonTu`), then `jhontu`: your spelling comes first.
5. Turn autocorrect off (the A with a tick above the keys) and try 1 again: exact Avro.

### Make the word files again
Put the sources named in `docs/LICENSES.md` in one folder, then `python3 data/build_dict.py FOLDER bn` and `en`.
Measure: `cd core && cargo run --release --example measure -- ../android/app/src/main/assets/bn.dict ../testdata/golden_casual.tsv show`.

## Phase 4: the feel, and voice typing. Built, waiting for a real phone
- **Voice typing** (owner's request, moved forward from "Later"). A microphone at the end of the strip. The keys stay, the words appear in the field while they are spoken, and it goes on after a pause until nothing more is said. It follows the layout: Bangla in Avro and Probhat, English in English. Pressing any key stops it and keeps the words. Never in password, incognito or number fields.
- **Conjunct menu**: hold a consonant. In Avro the conjunct becomes part of the word being typed, so suggestions still work.
- **Backspace slide**: slide left to mark words, slide back to undo, lift to delete.
- **One-handed mode**, left or right, from the strip or the settings.
- **Forgiving targets**: a tap near the edge of a key leans to the likelier letter. The middle of a key is always that key.
- **Vibration** (off, light, the phone's own, strong) and **key sound** (off by default).
- **TalkBack** reads each key's name and types with it. What holding a key offers is in TalkBack's actions menu.
- **Hidden page**: tap the name Obboy seven times in the app. Every distance and time of the gestures can be changed there, live. They all live in `Feel.kt`.
- **New front page** (owner's request): on or not, the keyboard as it looks now, the theme and layout in use, and six doors: themes, keys and size, words, voice, vibration and sound, clipboard.

### Tap accuracy, before and after forgiving targets
Simulated taps scattered around the middle of each key on a 360 dp wide screen. "Scatter" is one standard deviation. This is **not** a measurement of real thumbs.

| Scatter | Avro before | after | English before | after |
|---|---|---|---|---|
| 7 dp | 99.0% | 99.2% | 98.9% | 98.9% |
| 9 dp | 95.8% | 97.4% | 95.9% | 96.8% |
| 11 dp | 87.8% | 91.7% | 88.1% | 92.2% |
| 13 dp | 79.9% | 84.9% | 80.7% | 85.8% |

Since December 23: the height by dragging (↕ in the strip), a separate height for a phone on its side, and larger letters.
**Not tested:** voice with a real speech service (the tests use a stand-in), TalkBack by a person who uses it, vibration, sound and speed on a real phone.

### Try by hand
1. Tap the microphone, read the page, allow it. Then say a Bangla sentence. Slide the space bar to English and say an English one.
2. Tap the microphone and say nothing: it stops by itself. Turn the internet off and try again: it says so, unless Bangla is on the phone.
3. Type `r`, hold `k` and slide to ক্ষ, type `a`: রক্ষা.
4. Slide left from backspace and back, then left again and lift.
5. Tap the hand in the strip. The two buttons in the empty side make it wide again or move it over.
6. Turn TalkBack on and type a word.
7. If a gesture feels wrong, tap the name Obboy seven times and tell us which numbers feel right.

## Pictures, screenshots, tools, and every size of screen (owner's request). Built, waiting for a real phone
- **Four pages behind the smile**: emoji, GIFs, stickers, and faces made of signs like `:-)`. Each begins with those used last.
- **GIFs and stickers** with Bangla words, 67 ready ones, and any words of the person's own in 64 looks. They are made on the phone. Pictures and GIFs from the phone can be added.
- **A new screenshot** waits above the keys for five minutes, one tap away. The person shows the app the folder once. No permission to see photos.
- **Copied pictures** wait there too, and stay in the clipboard for a day. Not on Android 8.0: that Android lets no other app open them.
- **All tools on one page**, behind the four squares at the start of the strip.
- **A page to edit text**: move the cursor, mark, copy, cut, paste.
- **One-handed use** with three buttons beside the keys: full width, other side, height.
- **Every size**: `DevicesTest` looks at every page of the keyboard and of the app on 14 screens, from 280 dp to a tablet, upright and on its side, also with large letters. No key may be out of sight or too small, no word cut, and the keyboard may not take more than half of an upright screen.
- **Turning the phone** in the middle of a word or a lesson changes nothing: both go on where they were, and the line being written stays above the keyboard. The same when the keyboard is put away and called back, and the letters chosen in a box for numbers stay.

**Not done, and why:** searching GIFs on the internet, as some keyboards do. The app would need the internet permission, which it promises never to have.
**Not tested:** the real WhatsApp, Messenger and Imo. The tests send to a small app of their own that takes the same kinds of pictures. Real tablets and folding phones: only their sizes were tried.

### Try by hand
1. In WhatsApp tap the smile, then GIF, then a picture. Then the sticker page. Both should land in the chat.
2. On the GIF page tap the pencil, write a name, and see every GIF with it.
3. Take a screenshot, go back to the chat, tap the offer above the keys and show the folder. From then on each new screenshot is one tap away.
4. Copy a picture in the gallery or in Chrome, open a chat: it waits above the keys.
5. Tap the four squares, then "One hand". Try the three buttons beside the keys.
6. Tap the four squares, then "Edit text". Mark a word with the arrows and copy it.
7. Type `am`, turn the phone on its side and type `i`: আমি. Then open the emoji and the tools there.
8. In WhatsApp's search with the number pad tap কখগ, write a name, put the keyboard away and tap the box again: the letters are still there.

## Phase 5: first run, practice, privacy. Built, waiting for a person to try it
Done: three first steps with a live tick (turn on, choose, "how do you type now?"), then the first sentence with the keys to press shown above it. The app comes back by itself when the keyboard is turned on.
Seven Avro and seven Probhat lessons; a test types every one with the real core. A privacy page with one button that deletes learnt words, copied text, recent emoji and own themes.
The app's language can be changed inside the app. Every text is in `values/strings.xml` and `values-bn/strings.xml`.
Gone through on a small screen with large letters. Fixed: long notes that pushed step 2 off the screen, wordy answers, key hints that hid the field, a word broken in two, and "শব্দ" meaning both word and sound.

**Not tested:** a real person's first 60 seconds. The virtual phones do the whole first run, but a script is not a person.

### Try by hand
1. Give the phone to someone who has never changed a keyboard. Say nothing, and time them until "দারুণ হয়েছে!".
2. Open Practice and do one Probhat lesson.
3. Change the app to the other language from its first page.

## Phase 8, Android half: ready for closed testing on Google Play
Done: a signed App Bundle, with the key outside this repository; the bundle is checked like the APK. Store text, pictures, privacy policy, answers for the forms, and the owner's list of steps, all in `docs/store/`.
Tried with a throwaway key: the bundle builds and signs, and on an English phone Bangla is still inside.
Not done: nothing is uploaded. The privacy policy needs a name, an address, a date and a web page. The owner has decided to keep the label "অভ্র"; asking its owners for leave is on the list in `docs/store/RELEASE.md`.

## Website. Done, live on Vercel
One page in Bangla (`/`) and English (`/en/`), and the privacy policy. Words in `site/bn.json` and `site/en.json`, layout in `site/index.html`. That file is a pattern with blanks in it: only what the script writes to `build/site` can be put on the web.
The look is black, white and the red of Ekushey. The middle of the page remembers 21 February 1952 and sells nothing there. Sources disagree on the day Abdus Salam died (7 or 25 April), so the page gives no date for him.
It loads nothing from other sites and counts nobody. The moving keyboard plays back answers recorded from the real engine; it converts nothing itself.
Try it: `python3 scripts/site.py`, then open `build/site/index.html`. New store pictures: `python3 scripts/site_art.py`.
Main address: https://obboy.shovon.bd/. Checked at https://obboy.vercel.app/: both languages and the privacy policy open without a login. See `docs/store/RELEASE.md`, step 3.

## Phase 7: trying to break it. Reviewed, and the five faults fixed
The list, with a test for each fix: `docs/REVIEW.md`. `scripts/phone_test.sh` now also gives the virtual phones 10,000 random touches, turns them, changes light and dark, updates the app, restarts the phone, and measures times and memory.

Not done: a real low-cost phone, a phone call while typing, TalkBack with someone who needs it.

### Try by hand
1. Copy a word inside a browser's incognito address bar. Open Obboy's clipboard in another app: it is not there.
2. English, a "Full name" field in Contacts: every word starts with a capital.
3. Type fast and tap words in the strip: always the word you touched.

## Later
- The real engine on the website, so people can type there before installing. The word files make it a 4 MB download.
- Voice: offering to download Bangla speech to the phone, and saying "comma" or "new line".
- English words in Bangla letters by how they sound (`scholarship` for স্কলারশিপ). They need a pronunciation list.
- Undo and redo on the page to edit text. Moving stickers. Dragging a tool from the page onto the strip. Keys in two halves on a tablet.
- Moving a photo inside its frame in the theme maker. More drawn scenes.
- A sideways scroll through emoji search results. More Bangla search words (ঈদ finds no moon yet).
- Memory and speed on a real low-cost phone.
