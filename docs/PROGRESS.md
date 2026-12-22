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
a clipboard that keeps 24 hours,
shift and shift lock, two-thumb typing, backspace repeat, light and dark, rotation, the correct Enter key.

**Not tested:** a real phone, and WhatsApp, Messenger, Chrome and Gmail. The virtual phones have none of them signed in.
Speed on a phone is not measured either.

### Try by hand
1. Open Obboy, do both steps, and see each one get a tick.
2. In the practice line type `amar sOnar bangla`. Expect আমার সোনার বাংলা.
3. Flick up on `t`, then type `aka`. Expect টাকা.
4. In WhatsApp type a long sentence fast with two thumbs. No letter should be lost or swapped.
5. In WhatsApp tap into the middle of a word, type and delete there. Nothing else should change.
6. Slide the space bar sideways, type `ok`, slide again, carry on in Bangla.
7. In Chrome type a web address (English letters, `/` and `-` on the bottom row), then search on a web page.
8. In Gmail fill in To, Subject and the message. Enter should say next, next, new line.
9. Open a password field. No underline, and the strip stays empty.
10. Hold the space bar and choose প্রভাত. Type a sentence, turn the phone on its side and back, switch dark mode on.

Also worth a try: tap the smile, hold 👋 for skin tones, tap search and type `hasi`.
Copy something in WhatsApp, open the keyboard and tap the text offered above the keys.

## Next: Phase 3, suggestions
First step: propose word lists with sources and licences, and wait for approval.

## Later
- Phase 4: a gesture for moving the cursor, backspace slide to select, one-handed mode, height, TalkBack, sound and haptic settings.
- Pictures in the clipboard. A sideways scroll through emoji search results. More Bangla search words (ঈদ finds no moon yet).
- An "Open source licences" page before release.
- Memory and speed on a real low-cost phone.
