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
| Baloo Da 2 (words on stickers and GIFs) | from google/fonts | SIL OFL 1.1 | https://github.com/EkType/Baloo2 | **Modified**: weight 800 only, Bangla and basic Latin only, by `data/build_art.py`. Licence text ships beside the font. No reserved font name is declared. |
| Galada (words on greetings) | from google/fonts | SIL OFL 1.1 | https://github.com/googlefonts/Galada | **Modified**: Bangla and basic Latin only, by `data/build_art.py`. Licence text ships beside the font. Reserved font name: Lobster, which we do not use. |
| Fluent Emoji 3D, still and moving (the pictures on stickers and GIFs) | LobeHub's packages `@lobehub/fluent-emoji-3d` 1.1.0 and `@lobehub/fluent-emoji-anim-1` to `-4` 1.0.0 | MIT, Copyright (c) Microsoft Corporation. The packages: MIT, Copyright (c) LobeHub | https://github.com/microsoft/fluentui-emoji, https://github.com/microsoft/fluentui-emoji-animated, packed by https://github.com/lobehub/fluent-emoji | Microsoft's two repositories hold nothing but these pictures and put them under MIT. **Modified**: the few we use, made smaller by `data/build_art.py` |
| Bangla and English word counts and word pairs | Common Voice `server/data`, commit 01974e7: `sentence-collector.txt`, `wiki.bn.txt`, `wiki.en.txt`, `wiki.en.rerun-2021-11.txt` | CC0 1.0 | https://github.com/common-voice/common-voice | We ship only words and how often they occur, no sentences. `core/engine/src/pairs.bin` (how often one key follows another) is counted from the same files |
| Bangla word list (about 159,000 words) | riti `data/dictionary.json`, December 2026 | MPL-2.0 | https://github.com/OpenBangla/riti | **Unmodified source**, packed into `bn.dict` by `data/build_dict.py`. The licence asks us to say where the source is: the link here, and later in the app's licences page. riti does not say where it got the list |
| English word list | SCOWL 2020.12.07, sizes up to 60 | Own permissive licence, notice must be shown | http://wordlist.aspell.net | Its notice is in the app's licences page |

The logo, the app icon and all other icons are our own drawings. The logo comes from `scripts/logo.py`.
MIT and Apache ask for their notices to be shown. They are in `android/app/src/main/assets/licences.txt`, shown by "Open source licences" in the app.
The website (`site/`) uses the same two fonts, packed as WOFF2, with their licence texts in `fonts.txt` beside them.
Its headings use Tiro Bangla (SIL OFL 1.1, Tiro Typeworks, https://github.com/TiroTypeworks/Indigo, file from google/fonts), cut down to Bangla and basic Latin. It is not in the app.
The drawing of the Shaheed Minar on the website is our own, made by `scripts/site_art.py`.

## Used only to build or test, never shipped
| What | Licence |
|---|---|
| rupantor 0.3.0 (second Avro parser, for cross-checking) | MPL-2.0 |
| stringplus | MIT |
| serde, serde_json, serde_derive, itoa, syn, quote, proc-macro2, zmij | MIT or Apache-2.0, or MIT |
| Pillow (MIT-CMU), fonttools (MIT), brotli (MIT): make the pictures and fonts of the store and the website | see left |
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

The emoji on the emoji page are the phone's own pictures. We ship none of those.
The words on stickers and GIFs, their grounds, movement and layout are our own work.
Phase 3 needs word lists, and each needs approval before it is downloaded.
| Dakshina 1.0 Bangla romanisation lexicon (measuring only, downloaded when needed, not in this repository) | CC BY-SA 4.0, Google |
