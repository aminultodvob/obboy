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

## Next: Phase 3, suggestions
Waiting for approval of these word lists. Nothing has been downloaded.

| Use | Source | Licence | Still to check |
|---|---|---|---|
| Which Bangla words are common, and which follow which | Leipzig Corpora Collection, Bengali | CC BY for downloaded corpora, CC BY-NC for the rest of the site | The licence shown on the Bengali download itself |
| Which Bangla words exist | riti, about 159,000 words | MPL-2.0, in its own folder | Where riti got the list from |
| English words | SCOWL | Permissive, MIT-like | The notice in the release we take |
| English frequency | Leipzig, English | As above | As above |
| Measuring only, never shipped: how people spell Bangla in English letters | Dakshina, Google | CC BY-SA 4.0 according to a paper | Its own licence file |

Left out: FrequencyWords (share-alike, and the rights to the subtitles behind it are unclear).

## Later
- Stickers. They need their own drawings by an artist, and an app-side way to send pictures. No borrowed art.
- Moving a photo inside its frame in the theme maker. More drawn scenes.
- Phase 4: a gesture for moving the cursor, backspace slide to select, one-handed mode, height, TalkBack, sound and haptic settings.
- Pictures in the clipboard. A sideways scroll through emoji search results. More Bangla search words (ঈদ finds no moon yet).
- An "Open source licences" page before release.
- Memory and speed on a real low-cost phone.
