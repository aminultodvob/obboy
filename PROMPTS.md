# Obboy: prompts for Claude Code

**Set up once.** Make an empty folder like this, open a terminal in it, and start `claude`.

```
obboy/
  CLAUDE.md
  docs/SPEC.md
  testdata/golden_avro_strict.tsv
  testdata/golden_casual.tsv
```

**For each phase:** start a new session (or `/clear`), press Shift+Tab until it says plan mode, paste the prompt, read the plan, correct it, approve it. Test on your own phone before starting the next phase.

---

## Phase 0: Plan and skeleton

```
You are the lead engineer for Obboy, a Bangla and English keyboard for Android and iOS.
Read CLAUDE.md, docs/SPEC.md and both files in testdata/ completely before anything else.

First, plan only:
1. Check my machine: OS, Rust, Android SDK and NDK, Java, adb, Xcode. List what is missing and how to install it. iOS builds need a Mac; if this is not one, plan Android fully and leave iOS until I have a Mac.
2. Read the source, tests and licences of okkhor, riti and rupantor-rs. Recommend for each: use, fork, or only learn from, with reasons.
3. Check current official docs for everything in SPEC section 8. Tell me what changed.
4. Propose the core's public interface: events in, results out, memory ownership across JNI and Swift.
5. List the 5 biggest risks and the cheapest experiment to test each.
6. Ask me every question whose answer would change the design, all at once, each with your recommendation.

Wait for my approval. Then build only the skeleton:
- the repo structure from CLAUDE.md, git, formatting, linting, and CI that runs every check
- an Android keyboard that installs, can be enabled, and shows one key that inserts "ক" produced by the Rust core
- the same on iOS if this is a Mac
- docs/PROGRESS.md, docs/DECISIONS.md, docs/LICENSES.md, and the real commands in CLAUDE.md

Done when: the single check command passes, and you show me a screenshot of "ক" typed into a text field on an emulator or my phone.
Do not start on layouts or suggestions.
```

## Phase 1: Typing engine

```
Read CLAUDE.md, docs/SPEC.md sections 3 and 4, and docs/PROGRESS.md.
Goal: a Rust core that types strict Avro, Probhat and English correctly, tested without a phone.

Build, writing tests first:
- strict Avro from testdata/golden_avro_strict.tsv, compared code point by code point
- Probhat from the table in SPEC 4.2, with a test for every key in both states
- the state machine: composing, commit, backspace, cursor moved, field changed, layout switched
- the shared rules in SPEC 4.4
- a small command-line tool where I type keys and see the composing text, for trying it myself

Also test:
- typing any word one key at a time gives the same result as converting it at once
- random keys and backspaces never crash and never produce invalid text
- backspacing to empty always returns to a clean state

Done when: all tests pass, strict golden is 100%, and you show me the benchmark for one key press.
No suggestions yet. No UI work.
```

## Phase 2: Android keyboard I can use daily

```
Read CLAUDE.md, docs/SPEC.md sections 4, 5 and 7, and docs/PROGRESS.md.
Goal: an Android keyboard good enough that I can use it as my only keyboard for a day.

Before coding, make an HTML mockup of the phonetic, Probhat, English, symbols and number layouts at real phone size, light and dark, in two different visual directions. Show me both. Wait for my choice.

Then build:
- the custom-drawn key view with correct two-thumb typing, key preview, long-press and key repeat
- all layouts, layout switching, field-specific layouts, correct Enter action
- composing text that behaves in WhatsApp, Messenger, Chrome, Gmail and a password field
- system navigation bar, cutout, rotation and dark mode handled correctly
- an automated typing test that taps real key positions and checks the resulting text

Think hard about where Android keyboards usually break: cursor moved by the user while composing, web text fields, fast typing across a field change, the app being killed and restored.

Done when: the typing tests pass on an emulator with a small screen and one with a large screen, you show me screenshots of every layout, and you give me a 10-step list to try by hand on my phone.
```

## Phase 3: Suggestions that understand loose Bangla

```
Read CLAUDE.md, docs/SPEC.md sections 4.1 and 7, and docs/PROGRESS.md.
Goal: amra gives আমরা, taka gives টাকা, obboy gives অব্যয়.

Step 1, data. Propose sources for Bangla words, Bangla frequencies and English words, with the licence of each and whether we may ship it in a closed-source free app. riti's list has no frequencies and lacks some words, অব্যয় included. Wait for my approval before downloading.
Step 2, measure. Write a scoring tool that reports first-place and top-3 accuracy on golden_casual.tsv, plus a separate list of at least 300 loose spellings of common words. Build that list before tuning, show it to me to correct, and never tune on it.
Step 3, compare. Prototype at least two matching methods, for example a sound-based index and a weighted edit-distance search over the dictionary. Show accuracy, speed and memory in one table and recommend one.
Step 4, build the winner: ranking, suffixes, next word, safe autocorrect with backspace to undo, Smart and Classic modes, on-device learning, delete a learned word by long-press.

Never special-case a test word. If a target is missed, show me the failures grouped by cause instead of patching them one by one.

Done when: the targets in SPEC 7 are met or you show me honestly how far off they are, and typing on the phone is no slower than before this phase.
```

## Phase 4: The feel

```
Read CLAUDE.md, docs/SPEC.md section 5, and docs/PROGRESS.md.
Goal: the nine interactions in SPEC section 5, without making plain tapping worse.

Record a baseline of tap accuracy and touch-to-character time first.
Build one interaction at a time, in the order of the spec. After each one: run the baseline again, commit, and tell me how to try it. If plain tapping got slower or less accurate, fix that before moving on.

For flick-up, living keys and forgiving targets, put the thresholds in one file and add a hidden debug screen where I can change them live on my phone.

Then add emoji with Bangla and English search, clipboard history that skips password content and expires, and themes.

Done when: every interaction works on my phone, before and after numbers are in docs/PROGRESS.md, and TalkBack can type a full Bangla word.
```

## Phase 5: App, onboarding and practice

```
Read CLAUDE.md, docs/SPEC.md section 6, and docs/PROGRESS.md.
Goal: a person who has never changed a keyboard types a correct Bangla sentence within 60 seconds of opening the app.

Build the first run, settings with a live preview of the keyboard, the practice screen, and a privacy page that says in plain Bangla and English what is stored and where, with one button to delete it.
Every setting needs a sensible default. If you are about to add a setting because you are unsure of the right behaviour, ask me instead.

Then go through the app as my mother would, on a small phone with large text. Take a screenshot of every screen, list everything confusing, and fix it.

Done when: you show me the full first-run screenshots in both languages, and all text comes from translation files.
```

## Phase 6: iPhone (needs a Mac)

```
Read CLAUDE.md, all of docs/SPEC.md, docs/PROGRESS.md and docs/DECISIONS.md.
Goal: the same keyboard on iPhone, using the same Rust core.

Start with an experiment, not the full build: load the core and the real dictionaries in the keyboard extension and measure memory on a real iPhone. If it is above 30 MB, reduce it before building any UI.

Then build all layouts and the interactions from SPEC section 5 that iOS allows. List what iOS does not allow and what you suggest instead. Everything essential must work with Full Access off. Include the next-keyboard key, number and decimal layouts, and correct behaviour when the system switches to its own keyboard for passwords.

Follow iPhone habits where they differ from Android. Do not make it look like an Android keyboard on an iPhone.

Done when: the shared golden tests pass on iOS, memory on a real device is shown to me after 5 minutes of typing with emoji opened, and screenshots cover a small and a large iPhone.
```

## Phase 7: Try to break it

```
You did not write this code. You are a strict reviewer. Read CLAUDE.md, docs/SPEC.md and the whole codebase.

Check, with evidence for each:
1. Privacy: find any path where typed text could reach a log, crash report, backup, clipboard or network. Check the final Android manifest and iOS entitlements, not just the source.
2. Every row of SPEC section 7, measured on a release build.
3. Stability: 10,000 random touches, rotation, low memory, call during typing, language change, reboot, app update with saved words kept.
4. Every promise in SPEC sections 4 to 6: done, partly done, or missing.
5. Every licence in docs/LICENSES.md against what is actually shipped.

Report findings ordered by harm to the user, each with steps to reproduce. Do not fix anything until I have read the list. Then fix one at a time, each with a test that failed before the fix.
```

## Phase 8: Release

```
Read CLAUDE.md, docs/PROGRESS.md and docs/LICENSES.md.
Goal: ready for closed testing on Google Play, and TestFlight if iOS is done.

Check the current official rules first: target API level, 16 KB pages, Play Data safety form, tester requirements for new developer accounts, App Store guideline 4.4.1 and privacy labels.

Prepare: signed release builds with the keys kept outside the repo, app icon options, store text in Bangla and English, screenshots made from the real app, a privacy policy that matches what the code does, and answers for both privacy forms.
Do not mention Ridmik, Avro or Gboard in the app name or icon. Do not claim anything we have not measured.

Give me a checklist of the steps only I can do. Do not upload or publish anything yourself.
```

---

## Prompts to reuse any time

**Fix a bug**
```
Bug: [what I typed, in which app, on which phone, what appeared, what I expected].
Reproduce it first and write a test that fails because of it. Find the real cause and explain it in two sentences. Fix that cause, not the symptom. Show the test passing and check whether the same mistake exists elsewhere.
```

**Improve a screen**
```
Here is a screenshot: [attach]. Compare it with SPEC section 5. List the 5 things that hurt it most for someone typing one-handed in sunlight. Fix them, take a new screenshot, and show before and after.
```

**Continue after a break**
```
Read CLAUDE.md, docs/PROGRESS.md, docs/DECISIONS.md and the last 15 commits. Run every check. Tell me in under 10 lines where we are, what is broken, and the next step. Change nothing yet.
```

**Add words it got wrong**
```
These came out wrong: [typed → got → wanted]. Add them to the separate test list, not to the engine. Group them by cause, fix the biggest cause, and show accuracy before and after on both lists.
```
