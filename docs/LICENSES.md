# Licences

Everything we use that we did not write. Add a line here **before** adding the thing itself. No GPL or LGPL.

## Shipped inside the app
| What | Version | Licence | Source | Notes |
|---|---|---|---|---|
| okkhor (Avro parser) | 0.10.0 | MIT | https://github.com/gulshan/okkhor | unmodified, pinned |
| unicode-segmentation | 1.14.0 | MIT or Apache-2.0 | https://github.com/unicode-rs/unicode-segmentation | |
| jni-sys (type definitions) | 0.3.1, 0.4.1 | MIT or Apache-2.0 | https://github.com/jni-rs/jni-sys | |
| Kotlin standard library | 2.2.21 | Apache-2.0 | https://github.com/JetBrains/kotlin | |
| Noto Sans Bengali | from google/fonts | SIL OFL 1.1 | https://github.com/notofonts/bengali | **Modified**: fixed at normal width, weights 500 to 700. Licence text ships beside the font. No reserved font name is declared. |
| Figtree (English letters on keys) | from google/fonts | SIL OFL 1.1 | https://github.com/erikdkennedy/figtree | **Modified**: Latin letters and symbols only, weights 400 to 600. Licence text ships beside the font. |

The app icon uses the outline of the letter অ from Noto Sans Bengali. The other icons are our own drawings.
MIT and Apache ask for their notices to be shown. An "Open source licences" page is still to do before release.

## Used only to build or test, never shipped
| What | Licence |
|---|---|
| rupantor 0.3.0 (second Avro parser, for cross-checking) | MPL-2.0 |
| stringplus | MIT |
| serde, serde_json, serde_derive, itoa, syn, quote, proc-macro2, zmij | MIT or Apache-2.0, or MIT |
| memchr | Unlicense or MIT |
| unicode-ident | (MIT or Apache-2.0) and Unicode-3.0 |
| jni-sys-macros | MIT or Apache-2.0 |
| Android Gradle Plugin 8.13.2, Gradle 8.14.3, AndroidX Test, UiAutomator | Apache-2.0 |
| JUnit 4.13.2 | EPL-1.0 |
| Robolectric 4.16 | MIT |
| Android SDK and NDK r28c | Android SDK licence; the NDK toolchain is Apache-2.0 with LLVM exceptions |

## Data
| What | Version | Licence | Source | Notes |
|---|---|---|---|---|
| Emoji list with English and Bangla names and search words | emojibase-data 18.0.0 (Emoji 18) | MIT. The names come from Unicode CLDR, Unicode License v3 | https://github.com/milesj/emojibase | Reduced to what we use by `data/build_emoji.py` into `data/emoji.tsv` |

The emoji pictures are the phone's own. We ship none.
Phase 3 needs word lists, and each needs approval before it is downloaded.
