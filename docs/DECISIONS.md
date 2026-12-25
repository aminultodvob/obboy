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
| 16 | Phonetic keys show their symbol in the corner, not a Bangla hint | Owner's decision. The living hints of SPEC 5.2 stay as a setting, off by default |
| 17 | Password fields never read back their text, never compose, never show candidates | Rule 2. The cost: after moving the cursor there, backspace is sent as a plain delete key |
| 18 | Screenshots and most typing tests run on the JVM with the real Rust core. A few run on virtual phones in GitHub Actions | The first kind takes seconds, the second proves the real system works |
| 19 | Figtree for English letters on keys | Cleaner at key size than the Latin letters inside Noto Sans Bengali. 19 KB |
| 20 | Light falls from the top across the whole keyboard; the action key is round, like a kadam flower | Depth without decoration. One gradient for all keys, so drawing stays cheap |
| 21 | Sliding the space bar goes between English and the Bangla layout chosen in settings. No language key. Holding the space bar lists all layouts | Owner's request, and the habit from their present keyboard. It takes the gesture SPEC 5.4 gave to moving the cursor |
| 22 | Emoji moved forward from Phase 4 | Owner's request |
| 23 | Emoji pictures come from the phone, and emoji the phone cannot draw are hidden | Shipping our own set would add about 10 MB, and people receiving them would still see their own phone's version. The list itself is Emoji 18, so new ones appear when the phone gets them |
| 24 | Emoji search lives in the core, matches loosely spelt Bangla, and also reads the bare keys | `hasi`, `taka` and `love` all work in phonetic without switching layout |
| 25 | Recent emoji are stored on the phone and never recorded in private fields | Rule 2 |
| 26 | The phonetic layout is labelled অভ্র / Avro | Owner's decision: it is the word people look for. It names the typing rules only, never the app or its icon. Rule 8 says not to copy Avro's name, so ask the Avro team (OmicronLab) or a lawyer before the store release |
| 27 | Clipboard moved forward from Phase 4: 24 hours, up to 300 items, pinned items stay | Owner's request. Stored only in the app's private folder, never backed up |
| 28 | Not kept: text marked secret by the app that copied it, and anything copied while a password or incognito field is open | Rule 2. An app that does not mark a code as secret cannot be recognised, so a one-time code may be kept for a day. Settings can turn the clipboard off |
| 29 | Holding the full stop opens two lines of punctuation, in the order of the owner's present keyboard, comma first | Owner's request. In Bangla `.` and ঃ are added, because the key itself writes । |
| 30 | Ten themes in the app now, not in Phase 4 | Owner was not happy with one look. All are drawn in code, with no pictures or outside art. Ridmik's, Avro's and Gboard's themes were not copied |
| 31 | Sliding the space bar goes round all three layouts. This replaces row 21. To the right from Avro is English, to the left is Probhat | Owner's request. English stays one slide from Avro, and the same way back |
| 32 | Tapping a theme always shows it. If it is dark while the phone is light, following the phone turns off. The last light and last dark theme are both remembered | A tap that seems to do nothing would look broken |
| 33 | Glass themes are see-through paint over a soft picture made once, not live blur | Blur costs too much on cheap phones |
| 34 | A pressed key shrinks by 5% and new letters fade in over 0.16 s | Feels alive. Neither waits before typing, and both stop if the phone has animations off |
| 35 | Holding the space bar and then sliding moves the cursor, one whole letter at a time. The list of layouts moved to the language key | Owner's request. Where a letter begins and ends is a typing rule, so it is in the core (`cursor.rs`) |
| 36 | In password fields holding the space bar does nothing | Moving by letters needs the text before the cursor, and we never read a password |
| 37 | Extra language key, height (80 to 130%) and number row are settings with a live preview, which is the real keyboard made smaller | Owner's request. A drawing of the keyboard would drift away from the real one |
| 38 | Eight picture themes (river, crescent, alpona, paddy, flame tree, football pitch, kash, hills) are drawn by our own code | Owner wanted picture themes. No outside art, photos of people or club badges, so no rights to clear, and they add almost nothing to the download |
| 39 | Theme maker: a person picks a few colours or a photo, and the app works out the rest so that letters always stay readable | A free colour choice easily gives letters nobody can read. A test makes 60 random themes and three hard photos and measures each |
| 40 | A photo is chosen through the phone's own picker and a small copy is kept in the app's private folder | Needs no permission. The app never sees the rest of the gallery |
| 41 | "Boxes around the letters" is one switch for every theme | Owner asked to keep the opposite of each look, so each person has it their way |
| 42 | App pages wear the theme's colours without its picture | Names and settings on top of a moon or a boat were hard to read |
| 43 | Every theme is free. No store, no account, no download | Owner's decision, and there is no internet permission |
| 44 | Word counts come from Mozilla Common Voice (CC0) instead of the Leipzig corpora | Leipzig's site did not answer even after it was allowed. Owner approved the change. The licence is freer too |
| 45 | Suggestions walk the word tree and pay for each difference in spelling, instead of parsing first and then guessing | Only real words can come out, and one table of habits covers every spelling. No word is named in it |
| 46 | The exact Avro result shows while typing. The best word is lit up above and goes in with space | Changing the text under the finger at every key would flicker |
| 47 | If space comes before the suggestion is ready, the exact word goes in and is put right a moment later, unless something else was typed | Nothing may wait between touch and letter |
| 48 | Capitals mean the person knows the Avro rules, so then a real word they spelt exactly is kept | Avro users' habits must keep working |
| 49 | Sentences in the old written language (করিয়া, তাহার) are left out of the counts | They come from old books and pushed modern words down |
| 50 | Rude words are not offered unless typed in full | Nobody wants them by surprise. Typing them is never blocked |
| 51 | A new word is learnt after it was used twice, or picked once | A slip should not become a suggestion |
| 52 | Voice typing uses the phone's own speech service. Obboy still has no internet permission | Owner's request. A good Bangla speech model of our own would add hundreds of MB, and sending sound ourselves would break rule 1. The cost: that service, usually Google's, may send the voice over the internet |
| 53 | If the phone has the language installed, speech is recognised on the phone. A page explains where a voice goes before the microphone is asked for | People must be able to say no before anything is sent |
| 54 | The keys stay while listening, and any key ends it and keeps the words | Nothing to go back from. Tapping wins over everything else |
| 55 | The microphone is not there in password, incognito and number fields | Rule 2 |
| 56 | The table of conjuncts moved to the core. A conjunct picked in Avro becomes part of the word being typed | Rule 3. Before, it broke the word in two and suggestions stopped |
| 57 | Forgiving targets use how often one letter follows another, counted from our own word files (2.6 KB). They act only near the edge of a key | The middle always wins, so a careful tap is never changed. The user's own words are not used |
| 58 | Vibration as the phone does it, sound off, both hands: the defaults | The phone's owner has already chosen how much it shakes |
| 59 | The app opens on a front page with six doors, and each subject has its own page | Owner's request: one long list was hard to search. The idea of a front page with doors is common; the drawing, colours and arrangement are ours |
| 60 | Probhat keys stand where the owner's present keyboard has them: ে ো at the end of the first row, ৃ and ্ after ম. This replaces row 13 | Owner's request: Probhat users type from muscle memory. ৃ and ঁ no longer hide behind the comma and the full stop. ঞ is a flick on ৃ, ৎ is held on ত or ্, ্য is held on য়. The first row has twelve keys instead of ten, so each is a sixth narrower |
| 61 | Signs are shown without the dotted circle. This replaces row 12 | Owner's request: beside the sign it looked like a colon |
| 62 | Eight calm themes, first in the gallery: earth colours, no pure white or black, one accent, flat keys, no boxes behind the side keys | Owner's request: premium, minimal, easy on the eyes. Letters keep a contrast of about 12:1, small text at least 4.5:1, so they are soft but readable in the sun |
| 63 | In calm themes the small corner signs are not drawn (the space bar's arrows were hidden too, until row 73). Holding a key still offers them. A setting shows or hides the signs in any theme. Probhat keeps its second letters | The signs were most of the clutter. In Probhat they are half of the alphabet, not decoration |
| 64 | Muslin by day and Kohl by night are the default themes, instead of Monsoon (row 1). Monsoon stays in the gallery | Owner's choice. A theme someone has picked is kept; only those who never picked one see the change |
| 65 | The answer to "How do you type now?" sets three things: loose = Avro, Smart; a computer's Avro = Avro, Classic; Probhat = Probhat; new = Avro, Smart, with Bangla hints on the keys | One question instead of three settings. Only new people need the hints |
| 66 | While the first steps are open, the app looks every 0.4 seconds, for at most two minutes, whether the keyboard is on, and then comes back by itself | People get lost in the phone's settings. Android sends no message when a keyboard is turned on |
| 67 | "Delete all of this" keeps the settings | They hold no words. Losing the layout would feel like a fault |
| 68 | Nothing is copied to a new phone either | The page promises that everything stays on this phone |
| 69 | Bundles are not split by language | On an English phone Google would leave Bangla out, and the app's own language switch would fail |
| 70 | The release key is read from a file named in `OBBOY_SIGNING`. Without it the release is unsigned | The key can never reach the repository, and everyone can still build |
| 71 | The store name says "Bangla Keyboard" and names no other keyboard | Google's rules on names, and rule 8 |
| 72 | The phone's list says "Obboy Keyboard" (অব্যয় কিবোর্ড) on one line. The keyboard declares no subtype | Owner's request from a real phone. A subtype puts its own name above ours |
| 73 | The space bar shows an arrow on each side and three dots, one lit for the layout in use, in every theme | Owner's request: without them nobody could see that the bar slides |
| 74 | The logo: the letter অ as one round stroke with a red sun resting in its bowl, on green. The names অব্যয় and Obboy are drawn the same way, the dot in the first letter | Owner's choice: the shape out of four, and the colours of Bangladesh. The green is deeper than the flag's, or the red would not stand out. It is our own drawing |
| 75 | The logo is drawn once, in `scripts/logo.py`, which writes the app's icon and names and the store's pictures. In the app the names wear the theme's colour, and the sun stays red | One source, so they never drift apart |
| 76 | The label অভ্র stays for Google Play too (see 26) | Owner's decision. The risk is a complaint by the name's owners, so asking for their leave is on the release list |
| 77 | An ordinary alarm erases copied text after a day, late by up to an hour | Android gives exact alarms only by special permission, and starting with the phone needs one too. Fewer permissions matter more here than an hour |
| 78 | A word that leaves the strip under the finger is not typed at all | Nothing is better than the wrong word: a second tap costs less than finding the mistake |
| 79 | Where capitals go is decided in the core, from what the field asks for | Rule 3. The Android side only knew one of the three kinds |
| 80 | The height is dragged after a tap on ↕ in the strip, not by the keyboard's edge itself | An edge that always drags would be caught by thumbs reaching for a word |
| 81 | A copied text to paste hides ↕ for its five minutes | On a narrow phone there is no room for both, and pasting is what one wants just then |
| 82 | "Larger letters" starts switched on where the phone's own letters are at 130% or more | Someone who needs large letters has said so once already |
| 83 | Vibration and key sound run on a thread of their own, and late ones are dropped | Android 8 and 11 keep the app waiting for each, up to 29 ms for the slowest twentieth on a virtual Android 11 phone. Nothing may stand between touch and letter |
| 84 | The website is plain files built by one small script: one layout, one text file for each language, and the privacy policy taken from `docs/store/` | Two pages kept by hand drift apart, and a policy in two places will one day say two things |
| 85 | The website is published by Vercel at every push to the main branch (owner's choice), and never with an empty name, email or date | Google reads that page. A half-filled policy must not get out |
| 86 | The website's keyboard plays back recorded answers of the engine | Rule 3: no typing rules outside `core/` |
| 87 | The website speaks of the mother tongue and of 21 February 1952, in black, white and red, with Tiro Bangla for headings | Owner's request: the first page felt machine-made and without feeling. The part about the martyrs has no button and no feature in it, so their memory is not used to sell |
| 88 | Avro and Probhat work in address bars and e-mail fields too (owner's decision). A browser's bar opens in the person's own layout, an e-mail field in English | People search in a browser's bar. The price: someone who types in Avro and wants facebook.com slides to English first, or taps the Latin word in the strip |
| 89 | Bangla gets suggestions in an address bar even where the app asks for none, and nothing there is learnt | The app asks because of addresses. Avro without them writes আম্রা. What somebody looks up is not vocabulary |
| 90 | One autocorrect switch for Avro and English together, as A with a tick in the strip | It is what one reaches for when a name is changed against one's will. Two switches would need two buttons |
| 91 | Both symbol pages stand key for key where the owner asked, the same in Avro, Probhat and English: four rows, also with the number row on. The full stop there is a full stop, with the dari first under a hold | People find symbols by place, not by looking. The signs that lost a key (€ ₹ ¥ — – … ॥) are under a hold on £ _ and \|. The corners show in calm themes too. Password fields get no Bangla sign and nothing invisible there |
| 92 | The number pad has a key to the person's own letters, a space and the symbols, and the letters there have a key back. A PIN keeps numbers alone (owner's decision) | Search boxes such as WhatsApp's ask for a phone number and take a name. An app's wish is where a field begins, never a wall |
| 93 | In a number field the digits are 0 to 9 in every layout, Bangla gets suggestions, and nothing is learnt | An app looks numbers up in these digits. A name in a search box is nobody's vocabulary |
| 94 | A field that an app starts again keeps its page. One that turns into another kind starts afresh | Some apps restart the field at every letter, which threw people out of the symbols |
| 95 | A field that Android starts again in the middle of a word goes on with that word, its page and its Shift | Android does this whenever an app sets the text, and some do after every letter. Avro then fell apart into আমআর |
| 96 | Where an app wants no suggestions, Avro and Probhat still get them. English does not, and nothing is learnt there | The app means a dictionary. Loose Avro is spelt wrong without the words |
| 97 | Enter in a box of one line without an action is sent as the key | A line break is lost there, and the app waits for the key |
| 98 | A flick on a digit gives the kind the key does not write, whatever the digit setting; the letters in a password offer $ and not ৳ | With "Bangla everywhere" the flick gave the same digit again. A password has no Bangla sign |
| 99 | One result from the core changes the text of a field once at most, by marking the old words and writing over them | When an app sets its text anew, Android cuts the connection at that moment. A second change is lost: the word was taken out and never put back. Only the virtual phones showed it |
| 100 | News that the cursor moved is checked against the field, and ignored while the field does not answer | Android 11 says "the cursor is at the start" while an app is still setting its text. Believing it broke words apart. The check asks for no letters, so passwords stay unread |
| 101 | News of the cursor is ignored while the keyboard is writing | In our own app Android 11 gives it in the middle of the change, before the keyboard has noted what it did. Elsewhere it always comes afterwards |
| 102 | A word spelt exactly as typed is not taken away for one that is a little more common | `asbo` became এসব, though আসবো is right by the rules and an everyday word. The other word must now be clearly ahead. On 300 words never tuned on, the right word came first 81.3% of the time instead of 79.7% |
| 103 | GIFs and stickers are made on the phone, with Bangla words on them. Nothing is searched on the internet | A search needs the internet permission, and rule 1 says the app never has it. Tenor, where most keyboards search, closed its service to other apps on 30 June 2026, and GIPHY wants approval and money for a released app |
| 104 | The pictures on them are Microsoft's Fluent Emoji 3D (MIT), the letters Baloo Da 2 and Galada (OFL). Grounds, movement and words are ours | Good drawings that may be shipped, in 2.8 MB. Nobody else has them with these words |
| 105 | A picture goes into a field only if the app says it takes that kind. Anywhere else the phone's own list of apps opens | A picture that vanishes is worse than one more tap. WhatsApp's own kind for stickers is used where a field names it. **Not tried in the real WhatsApp** |
| 106 | No permission to see photos. The person shows the app the folder of screenshots once, in the phone's own page for folders. Without it the keyboard knows only that something came into that folder, and offers the page three times at most | With the permission a keyboard could see every photo, and Google Play gives it only to apps that are about photos. The price is two taps, once |
| 107 | A copied picture is kept like copied text: a day, or pinned. Twelve at most, 10 MB each | People copy a picture to paste it a moment later. Without a limit they would fill the phone. A screenshot that the phone also copies by itself is offered once, not twice |
| 108 | Four squares at the start of the strip open one page with all twelve tools | The strip had grown to eight icons, and nobody knew them all. On the page each has a name, and says whether it is on |
| 109 | A page for the cursor: arrows, start and end, mark, copy, cut, paste. It moves by whole letters like the space bar does | On a small phone it is hard to touch the right place in a line, and harder to drag the two handles |
| 110 | One-handed use has three round buttons beside the keys: full width, other side, height | The empty side is where the other hand is not, so nothing is in the way there |
| 111 | "On its side" now means wide and low, not only wider than high | A tablet lying down has room for the number row and for large keys. It was treated like a phone |
| 112 | Everything on the keyboard is a tenth larger from 600 dp on, a fifth from 720 dp on. In one-handed use the keys are never wider than 420 dp | A tablet is held further away, and a thumb is no longer because the screen is |
| 113 | The app's own pages are at most 680 dp wide, the gallery of themes 1000 | Lines across a whole tablet are hard to read |
| 114 | Pages that the keyboard opens (voice, screenshots, theme maker) stand apart from the app | Before, the way back led to the app's front page and not to the chat |
| 115 | The box to try the keyboard in the app takes pictures | It is the first place where people try a sticker, and there it opened the list of apps |
| 116 | No "নমস্কার" on any sticker or GIF, and TalkBack calls 🙏 "জোড় হাত", as it calls it "folded hands" in English (owner's decision) | It stays in the word list, for those who type it |
| 117 | At most 90 letters on a GIF or sticker of one's own | More cannot be read on it, and the drawing of a very long text pasted there would never have ended |
| 118 | After a copied picture is sent, every screenshot taken from then on is new | Some phones copy each screenshot by themselves, and the same picture must not be offered twice. So everything within six seconds of the copy counted as the same, and a screenshot taken in those seconds was never offered. The virtual Android 11 phone found it |
| 119 | A third virtual phone, with Android 8, the oldest the app is made for | Many people have old phones, and what an old Android does differently cannot be seen on a new one. It showed the next two at once |
| 120 | An icon's path is made as large as it is drawn. The canvas is not stretched | Before Android 9 a path was painted at its own size and that picture stretched, so every icon was a little blurred |
| 121 | A round box gets its corners before its colour, and a box to write in has no touch colour | Android 8 otherwise takes it for a square one and colours the corners too. In a box to write in, the touch colour stayed as long as the cursor was there and made it dull |
| 122 | On Android 8.0 a picture copied in another app is not offered | That Android lets nobody open it ("the system cannot issue a Uri permission grant"). Screenshots, stickers and GIFs work there |
| 123 | In the app's own pages the line one writes is always above the keyboard, also on a phone held sideways. There a lesson stands beside its field, and the title and the pictures of the other pages make room | A phone lying down has little more than two lines above the keyboard. The end of a longer text, and the keys that a lesson shows, were behind it or above the screen. A test looks at every line of every lesson on five screens |
| 124 | Turning the phone in the middle of a lesson, or of the first run, keeps the place | The page is made anew then. It began again with the first word and called what was already written wrong |
| 125 | The front page follows a theme or a layout chosen from the keyboard at once, and every icon with it | Both are on the screen at the same time. The page kept the old colours until one came back to it, and the back arrow could hardly be seen after a change from dark to light |
| 126 | A word that was open when its field ended goes on in the field that starts next, if the last 32 letters before the cursor are the same | Turning the phone makes most apps build their page anew. What was typed so far counted as finished, so `am`, a turn and `i` gave আমই instead of আমি. The rule is in the core, and it asks for the same text so that no word ever goes on in another field |
| 127 | Autocorrect turned on or off in the middle of a word counts for that word | The strip went on showing the old choice, and the space bar took neither |
| 128 | Where the cursor is gets written into what Android told of the field | When the phone is turned or the keyboard comes back, Android tells once more how the field began. In an address bar all of it was selected then, so the first Backspace did nothing and the open word broke in two |
| 129 | A number or e-mail field keeps the layout chosen in it when the keyboard comes back or the phone is turned | Whoever wrote a name in a search box for numbers, put the keyboard away to see what was found and tapped the box again, had the numbers again. A new page is known by its text, by the rule of 126. The next field begins as always |
| 130 | A field that did not say what is in it when it started is asked again when Android starts it again or half a second later, and once before the first key | Android 16 mostly cuts the line to the app while the phone turns, and gives a new one a moment later. The word then broke after all. Asking again on every key would slow down fields that never answer |
