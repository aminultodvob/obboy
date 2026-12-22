# Phase 0 plan

Status: waiting for approval. Nothing in `core/`, `android/` or `ios/` exists yet.

## 1. Build machine
Checked: the Linux cloud container this work runs in, not your own computer.

| Tool | State | Needed |
|---|---|---|
| Rust 1.97, Java 21, Gradle 8.14 | present | nothing |
| Rust Android targets | missing | `rustup target add` for arm64, armv7, x86_64 |
| Android SDK, NDK r28+, adb | missing | command-line tools from `dl.google.com`, which the container's network blocks |
| Android emulator | cannot run fast (no `/dev/kvm`) | run it in GitHub Actions, or use a real phone |
| Xcode | not possible on Linux | a Mac. Android first, iOS waits |

## 2. Existing engines
Read, built and run against `testdata/` on this container.

| Project | Licence | Result | Recommendation |
|---|---|---|---|
| okkhor 0.10.0 | MIT, no dependencies | strict file 186/186, about 0.6 µs a word | **Use** its parser, pinned. Skip its keystroke editor: it is for computers that type over text, and phones have a composing region |
| rupantor 0.3.0 | MPL-2.0 | strict file 186/186 | **Test only**: second opinion in random tests, never shipped |
| riti (f0683f3) | MPL-2.0 | casual file: first 41/55 (75%), top 3 48/55 (87%), anywhere 54/55 | **Learn from** its code. Its word list is a candidate for Phase 3, in its own MPL folder |

What this showed:
- riti finds almost every wanted word but ranks it too low (`valo`, `brishti`, `bari`, `choto` sit at place 4 or 5). Word frequency is the missing part, so data matters more than a cleverer matcher.
- Those percentages are for the list you wrote. The untuned list will probably score lower.
- On 100,000 random strings okkhor and rupantor differed on 663. In 662 of them a colon stood before a digit; the other was `rrr`. okkhor turns `10:30` into ১০ঃ৩০. Our core must keep a colon between digits, as it does for `15.5`.
- SPEC and the Phase 3 prompt say riti's list lacks অব্যয়. The current list contains it.

## 3. Platform facts (SPEC section 8)
| Fact | Now |
|---|---|
| New Play apps target API 36 | Still true. API 37 is required from August 2027 |
| 16 KB pages | Still true. Google's pages give different deadlines, so we comply from the first build (NDK r28+, AGP 8.5.1+) |
| New since SPEC: `onCustomImeSwitcherButtonRequestedVisible` in API 36 | When the system asks, we must show a button that switches keyboards |
| New since SPEC: edge-to-edge cannot be turned off at target 36 | Affects the settings app |
| New since SPEC: Android developer verification | Live in a few countries, worldwide in 2027. Affects sharing the APK outside Play. Installing with adb still works |
| New personal Play accounts | 12 testers for 14 days in a row before production |
| App Store 4.4.1 | Still true. It also bars using keyboard buttons for other behaviours, so space and backspace gestures must stay about typing |
| iOS Full Access limits | Still true |
| Bijoy and the national layout | Disputed, as SPEC says. I did not confirm how the 2010 complaint ended. Both stay out |

Sources:
[Play target API](https://support.google.com/googleplay/android-developer/answer/11926878),
[API 37 date](https://developer.android.com/blog/posts/google-play-adaptive-quality-standards),
[16 KB pages](https://developer.android.com/guide/practices/page-sizes),
[InputMethodService changes in 36](https://developer.android.com/sdk/api_diff/36/changes/android.inputmethodservice.InputMethodService),
[Android 16 changes](https://developer.android.com/about/versions/16/behavior-changes-16),
[developer verification](https://developer.android.com/developer-verification),
[Play testers](https://support.google.com/googleplay/android-developer/answer/14151465),
[App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/),
[iOS open access](https://developer.apple.com/documentation/uikit/configuring-open-access-for-a-custom-keyboard),
[Bijoy, WIPO](https://www.wipo.int/ipadvantage/en/details.jsp?id=2624),
[Bengali input methods](https://en.wikipedia.org/wiki/Bengali_input_methods).
These were read through search results, not page by page. Check again before release.

## 4. The core's interface
One opaque session per keyboard. One event in, one result out, on the main thread. Suggestions are a separate call on a worker thread.

```c
ObSession *ob_new(const char *data_dir, const char *user_dir);
void       ob_free(ObSession *);

// kind: KEY, BACKSPACE, SPACE, ENTER, CURSOR_MOVED, FIELD_CHANGED, LAYOUT, PICK
// Writes one result into out. If cap is too small, returns the size needed and
// keeps the result for ob_last, so an event is never applied twice.
size_t ob_event(ObSession *, uint32_t kind, uint32_t arg,
                const uint8_t *text, size_t len, uint8_t *out, size_t cap);
size_t ob_last(ObSession *, uint8_t *out, size_t cap);

// Any thread. Works on a snapshot. The reply carries the generation it was made for.
size_t ob_suggest(ObSuggester *, const uint8_t *snapshot, size_t len,
                  uint8_t *out, size_t cap);
```

- **A result holds** generation, characters to delete, commit text, composing text, key hints and a snapshot for `ob_suggest`. The app drops any suggestion whose generation is not the current one.
- **Memory:** the app owns every buffer, the core owns the session, and no pointer to Rust memory is ever handed out. Android reuses one direct `ByteBuffer`, so a key press creates no garbage. Swift reuses one `[UInt8]`.
- **Text is UTF-8.** Counts are given in UTF-16 units, because both Android and iOS count that way.
- **Failure:** a panic is caught at the boundary, returns an error code and resets the session. It never carries the typed text.
- **Privacy:** `FIELD_CHANGED` carries a private flag. While it is set, `ob_suggest` returns nothing and learning is off inside the core.

## 5. Five biggest risks
| Risk | Cheapest experiment |
|---|---|
| Loose spelling misses 85% / 95% | Add frequencies to riti's list, re-rank, score both lists before any UI work |
| Web fields and chat apps mishandle composing text | Skeleton keyboard typed by hand in Chrome, WhatsApp and Messenger, in week one |
| Lag on a 2 GB phone | Skeleton with a full key view and a frame trace, on the cheapest phone you can get |
| Flicks steal taps | Log-free hit counter on the debug screen: 200 taps each with flick on and off |
| iOS kills the extension for memory | Load the real dictionaries in an empty extension on a real iPhone, before any iOS UI |

## 6. Look and Probhat arrangement
Typeable mockup: `docs/mockups/keyboard.html`. Its small parser wrapper is in `docs/mockups/parser/`. The mockup is throwaway and nothing in it goes into the app.

Proposed places for Probhat's extra keys (all letters keep their position):

| Key | Where | Tap | Flick up | Hold |
|---|---|---|---|---|
| `[` | right of l | ে | ৈ | |
| `/` | right of m | ্ | ৎ | ঞ ৎ |
| `]` | right of space | ো | ৌ | |
| `.` | beside enter | । | ঁ | |
| `,` | left of space | , | ৃ | |

ZWNJ, ZWJ and `?` are not placed in the mockup yet. Proposal: hold ্ for the joiners and hold । for `?`.

Font finding: Anek Bangla puts ু and ূ in the wrong place on a bare key, and Hind Siliguri's ১ is hard to recognise. Noto Sans Bengali did both correctly. All three are under the SIL Open Font License.

## 7. Questions
1. **Look:** Alta or Monsoon? Recommend Alta: larger letters, best in sunlight, least like other keyboards. Key outlines can be an accessibility option.
2. **Probhat:** is the arrangement above right for your fingers? Recommend yes, then test with a real Probhat user.
3. **App ID:** it can never change after release. Recommend `com.obboy.keyboard`, or one based on a domain you own.
4. **Oldest Android:** recommend Android 8.0 (API 26), with 32-bit ARM included for cheap phones.
5. **Testing:** which phone do you have? Recommend a real phone plus an emulator in GitHub Actions.
6. **iOS:** do you have, or will you have, a Mac? Recommend finishing Android first either way.
7. **SPEC fixes:** may I add the `10:30` rule and correct the অব্যয় note? Recommend yes.
8. **Pace:** may I go through Phases 0 to 2 without stopping, then stop for your approval of the word lists? Recommend yes.

## 8. After approval
Skeleton only: repo structure, formatting, linting, CI, a one-key ক keyboard on Android through the Rust core, and `PROGRESS.md`, `DECISIONS.md`, `LICENSES.md`.
