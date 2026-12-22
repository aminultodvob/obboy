# Decisions

Newest last. Each has the choice and the reason.

| # | Choice | Reason |
|---|---|---|
| 1 | Look: Monsoon, solid white keys on rain teal with a kadam-yellow action key. Dark version follows the system | Picked by the owner from two typeable mockups. Dark letters on solid white stay readable in sunlight |
| 2 | Android first, iOS waits for a Mac | iOS cannot be built on Linux |
| 3 | Android 8.0 (API 26) and up, 32-bit ARM included | Low-cost phones are the main audience |
| 4 | App ID `com.obboy.keyboard` | Cannot change after the first store release |
| 5 | okkhor as the Avro parser, inside our own state machine | 186 of 186 strict rows, MIT, no dependencies. Its own keystroke editor is made for computers and has no composing text |
| 6 | rupantor in tests only | A second opinion on random input, with nothing of it shipped |
| 7 | A colon after a digit stays a colon | Both parsers turn `10:30` into ১০ঃ৩০. SPEC 4.4 asks for ১০:৩০ |
| 8 | One event in, one result out through one shared memory block | No garbage per key press, so no pauses while typing |
| 9 | Keys and strip are one hand-drawn view | A key press costs one redraw and no layout pass |
| 10 | Letters commit when the finger lifts, or when the next finger lands | Needed for flicks and holds, and keeps two-thumb typing in order. Backspace acts at once |
| 11 | Noto Sans Bengali for key labels | Anek Bangla misplaces ু and ূ on bare keys, and Hind Siliguri's ১ is hard to read small |
| 12 | Letters that need a base are shown with a dotted circle | A bare ি or ্ is hard to recognise |
| 13 | Probhat extras: ে beside ল, ্ beside ম (flick ৎ, hold ঞ), ো beside space | Approved with the plan. Every letter position is unchanged |
| 14 | Number row on by default in portrait, with a switch. Off when the phone is on its side | The owner's daily keyboard has one. Moved forward from Phase 4 because "my only keyboard for a day" needs it |
| 15 | Holding a letter types a symbol, at the positions people already know. In phonetic, conjuncts follow in the same menu | The habit carries over with nothing to relearn. SPEC 5.6 put conjuncts first; now they are one slide away, because phonetic users can also simply type them |
| 16 | No symbol shown on phonetic letter keys | The living Bangla hint needs that space. English keys show the symbol |
| 17 | Password fields never read back their text, never compose, never show candidates | Rule 2. The cost: after moving the cursor there, backspace is sent as a plain delete key |
| 18 | Screenshots and most typing tests run on the JVM with the real Rust core. A few run on virtual phones in GitHub Actions | The first kind takes seconds, the second proves the real system works |
