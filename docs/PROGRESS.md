# Progress

## Phase 0: plan, setup. Done
Plan approved, repository laid out, `./check.sh` runs every check, GitHub Actions runs it on every push.
Not done: anything for iOS (no Mac).

## Phase 1: the core. Done
Strict Avro (186 of 186), Probhat, English, the state machine, a command-line tool to try it.
One key press takes under 0.001 ms at the 95th percentile. That was measured on the build machine, not on a phone.

## Phase 2: the Android keyboard. Done, waiting for a day of real use
Phonetic, Probhat, English, symbols, number pad, email and web address layouts. Number row, symbols on hold, flick,
emoji (Emoji 18) with tabs, recents, skin tones and Bangla or English search,
a clipboard that keeps 24 hours, 28 themes with a gallery and a theme maker (own colours or photo), boxes on or off,
shift and shift lock, two-thumb typing, backspace repeat, light and dark, rotation, the correct Enter key.

**Tested** on two virtual phones by GitHub Actions, 5 of 5 on each: a small one with Android 11 and a large one with Android 16.
They type, slide, rotate, search emoji and paste, through the real keyboard.

**Not tested:** a real phone, and WhatsApp, Messenger, Chrome and Gmail. The virtual phones have none of them signed in.
Speed on a phone is not measured either.

### Try by hand
1. Open Obboy, do both steps, and see each one get a tick.
2. In the practice line type `amar sOnar bangla`. Expect আমার সোনার বাংলা.
3. Flick up on `t`, then type `aka`. Expect টাকা.
4. In WhatsApp type a long sentence fast with two thumbs. No letter should be lost or swapped.
5. In WhatsApp tap into the middle of a word, type and delete there. Nothing else should change.
6. Slide the space bar right, type `ok`, slide left, carry on in Bangla. Slide left again for Probhat.
7. In Chrome type a web address (English letters, `/` and `-` on the bottom row), then search on a web page.
8. In Gmail fill in To, Subject and the message. Enter should say next, next, new line.
9. Open a password field. No underline, and the strip stays empty.
10. Hold the space bar, then slide: the cursor moves by whole letters. In the app, turn on the extra language key, change the height, and see the preview follow. Hold the new key and choose প্রভাত. Type a sentence, turn the phone on its side and back, switch dark mode on.

Also worth a try: tap the smile, hold 👋 for skin tones, tap search and type `hasi`.
Tap the palette above the keys and try each theme. Tap + there to make your own, once with a photo of yours. Turn "Boxes around the letters" off and on.
Copy something in WhatsApp, open the keyboard and tap the text offered above the keys.

## Phase 3: words and suggestions. Done for Android, waiting for a day of real use
- 194,571 Bangla and 124,730 English words with how common they are and what follows what.
- Loose spelling (`amra`, `taka`, `porikkha`), endings on known words, the word before, the next word before anything is typed.
- Smart (default) and Classic, a switch in the app. The exact Avro result and the typed letters are offered too.
- English: spelling, apostrophes and capitals are put right only when it is clear.
- Backspace right after a correction brings back what was typed.
- Learns this person's words on the phone. They can be forgotten in the app. Never in password, incognito, number, email or address fields, or where an app asks for no suggestions.
- An "Open source licences" page.

| Measured on the build machine | Target | Result |
|---|---|---|
| `golden_casual.tsv`, right word first / in the first three | 85% / 95% | 94.5% / 98.2% |
| 300 other words, never tuned on | 75% / 90% | 79.7% / 92.0% |
| Time for suggestions, 95th percentile | 30 ms on a phone | 0.35 ms here. **Not measured on a phone** |

The 300 words are spellings that at least two people gave in Google's Dakshina list, for words seen at least 10 times
in everyday sentences. Costs were chosen on a different part of that list. The first run on the 300 gave 79.3% / 87.7%;
the rules added after it came from the other part.

Not done: joining the parts of a word when the cursor is inside it, two-word context, Bangla autocorrect in Probhat (it only offers).

### Try by hand
1. Type `amra apni taka obboy`. Expect আমরা আপনি টাকা অব্যয়.
2. Type `amra`, space, then Backspace once: আম্রা comes back, and stays if you press space.
3. In English type `teh`, `dont`, `i`. Expect the, don't, I.
4. Type a name three times with capitals (`jhonTu`), then `jhontu`: your spelling comes first.
5. Turn "Smart spelling" off and try 1 again: exact Avro.

### Make the word files again
Put the sources named in `docs/LICENSES.md` in one folder, then `python3 data/build_dict.py FOLDER bn` and `en`.
Measure: `cd core && cargo run --release --example measure -- ../android/app/src/main/assets/bn.dict ../testdata/golden_casual.tsv show`.

## Later
- English words in Bangla letters by how they sound (`scholarship` for স্কলারশিপ). They need a pronunciation list.
- Stickers. They need their own drawings by an artist, and an app-side way to send pictures. No borrowed art.
- Moving a photo inside its frame in the theme maker. More drawn scenes.
- Phase 4: a gesture for moving the cursor, backspace slide to select, one-handed mode, height, TalkBack, sound and haptic settings.
- Pictures in the clipboard. A sideways scroll through emoji search results. More Bangla search words (ঈদ finds no moon yet).
- Memory and speed on a real low-cost phone.
