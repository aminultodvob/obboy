//! The state machine, tested through a model of a text field.
use obboy_core::{Capitals, Digits, Event, Field, Layout, Output, Session};

/// A text field that applies results the way the phone does.
struct Screen {
    s: Session,
    done: String,
    comp: String,
}

impl Screen {
    fn new(l: Layout) -> Self {
        let mut s = Session::new();
        s.apply(Event::Layout(l));
        Screen {
            s,
            done: String::new(),
            comp: String::new(),
        }
    }
    fn ev(&mut self, e: Event) -> &mut Self {
        let mut r = self.s.apply(e.clone());
        if matches!(e, Event::Field { .. }) {
            // The text is there already. What is still open is at its end.
            assert!(r.commit.is_empty() && r.delete == 0 && !r.finish);
            self.done.push_str(&std::mem::take(&mut self.comp));
            self.done = self.done.strip_suffix(&r.composing).unwrap().into();
            self.comp = r.composing;
            return self;
        }
        if r.delete_key && !self.done.is_empty() {
            // The phone looks at the real text and asks again.
            let before = self.done.clone();
            self.s.apply(Event::CursorMoved {
                before,
                after: None,
            });
            r = self.s.apply(e);
        }
        if r.finish {
            self.done.push_str(&std::mem::take(&mut self.comp));
        }
        let u: Vec<u16> = self.done.encode_utf16().collect();
        let keep = u
            .len()
            .checked_sub(r.delete as usize)
            .expect("deleted too much");
        self.done = String::from_utf16(&u[..keep]).expect("split a character");
        self.done.push_str(&r.commit);
        self.comp = r.composing.clone();
        self
    }
    fn keys(&mut self, k: &str) -> &mut Self {
        for c in k.chars() {
            self.ev(if c == ' ' {
                Event::Space
            } else {
                Event::Key(c)
            });
        }
        self
    }
    fn text(&self) -> String {
        format!("{}{}", self.done, self.comp)
    }
    /// The phone is turned: the app builds its page anew, with the same text in the same field.
    fn turn(&mut self) -> &mut Self {
        let all: Vec<char> = self.text().chars().collect();
        let before: String = all[all.len().saturating_sub(64)..].iter().collect();
        // The settings are read anew, and for a moment there is no field at all.
        self.s.apply(Event::Digits(Digits::Auto));
        self.s.apply(text_field(""));
        self.ev(text_field(before))
    }
}

fn text_field(before: impl Into<String>) -> Event {
    Event::Field {
        field: Field::Text,
        private: false,
        capitals: Capitals::Sentences,
        before: before.into(),
    }
}

#[test]
fn space_commits_the_strict_word() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami");
    assert_eq!((t.done.as_str(), t.comp.as_str()), ("", "আমি"));
    t.keys(" ");
    assert_eq!((t.done.as_str(), t.comp.as_str()), ("আমি ", ""));
}

#[test]
fn backspace_in_composing_removes_the_last_latin_letter() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("kh").ev(Event::Backspace { selection: false });
    assert_eq!(t.comp, "ক");
    t.ev(Event::Backspace { selection: false });
    assert_eq!(t.text(), "");
    assert_eq!(t.s, Screen::new(Layout::Phonetic).s, "not a clean state");
}

#[test]
fn backspace_in_finished_text_never_leaves_a_joiner() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("rZab ").ev(Event::Backspace { selection: false });
    let mut seen = vec![t.text()];
    while !t.text().is_empty() {
        t.ev(Event::Backspace { selection: false });
        assert!(
            !t.text().ends_with(['\u{200c}', '\u{200d}']),
            "{:?}",
            t.text()
        );
        seen.push(t.text());
    }
    // ব, া, য, hasanta (its joiner goes too), র
    assert_eq!(seen.len(), 6);
}

#[test]
fn backspace_removes_a_whole_emoji() {
    for emoji in ["😀", "👍🏽", "👩‍👩‍👧", "🇧🇩", "❤️"] {
        let mut t = Screen::new(Layout::Phonetic);
        t.ev(Event::Text("ক".into())).ev(Event::Text(emoji.into()));
        t.ev(Event::Backspace { selection: false });
        assert_eq!(t.text(), "ক", "{emoji}");
    }
}

#[test]
fn backspace_with_nothing_known_asks_the_phone_to_delete() {
    let mut s = Session::new();
    let r = s.apply(Event::Backspace { selection: false });
    assert!(r.delete_key && r.delete == 0);
    let r = s.apply(Event::Backspace { selection: true });
    assert!(r.replace_selection && !r.delete_key);
}

#[test]
fn moving_the_cursor_finishes_the_word_where_it_is() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami").ev(Event::CursorMoved {
        after: None,
        before: "আ".into(),
    });
    assert_eq!((t.done.as_str(), t.comp.as_str()), ("আমি", ""));
    t.keys("k");
    assert_eq!(t.comp, "ক");
}

#[test]
fn changing_field_forgets_the_word() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami");
    let r = t.s.apply(Event::Field {
        field: Field::Text,
        private: false,
        capitals: Capitals::Sentences,
        before: String::new(),
    });
    assert!(r.commit.is_empty() && r.composing.is_empty() && r.delete == 0);
    assert_eq!(t.s.composing(), "");
}

#[test]
fn turning_the_phone_does_not_break_the_word() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("tumi am").turn();
    assert_eq!((t.done.as_str(), t.comp.as_str()), ("তুমি ", "আম"));
    t.keys("i").turn().keys("k ");
    assert_eq!(t.text(), "তুমি আমিক ");
    // Nothing is open here.
    t.turn().keys("i");
    assert_eq!((t.done.as_str(), t.comp.as_str()), ("তুমি আমিক ", "ই"));
    // A long text, of which the phone tells only the end.
    let mut t = Screen::new(Layout::Phonetic);
    t.keys(&"ami ".repeat(40)).keys("am").turn().keys("i");
    assert_eq!(t.text(), "আমি ".repeat(41).trim_end());
}

#[test]
fn turning_the_phone_keeps_what_was_chosen_in_a_field() {
    let start = |field, before: &str| Event::Field {
        field,
        private: false,
        capitals: Capitals::Sentences,
        before: before.into(),
    };
    for (field, first) in [
        (Field::Number, Layout::Number),
        (Field::Email, Layout::English),
    ] {
        let mut s = Session::new();
        s.apply(start(field, "017 "));
        assert_eq!(s.layout(), first);
        s.apply(Event::Layout(Layout::Phonetic));
        s.apply(Event::Key('a'));
        s.apply(Event::Key('m'));
        for _ in 0..2 {
            s.apply(text_field(""));
            assert_eq!(s.apply(start(field, "017 আম")).composing, "আম");
            assert_eq!(s.layout(), Layout::Phonetic);
        }
        // The app is too busy at first to say what is in the field.
        s.apply(start(field, ""));
        s.apply(Event::Layout(Layout::Phonetic));
        assert_eq!(s.apply(start(field, "017 আম")).composing, "আম");
        // Also with no word open, and after looking at another field.
        s.apply(Event::Space);
        s.apply(start(field, "018 "));
        assert_eq!(s.layout(), first, "another field begins as always");
        s.apply(start(field, ""));
        assert_eq!(s.layout(), first, "an empty one may be any");
        s.apply(start(field, "017 আম "));
        assert_eq!(s.layout(), Layout::Phonetic);
        // Something was written elsewhere since.
        s.apply(text_field(""));
        s.apply(Event::Key('k'));
        s.apply(start(field, "017 আম "));
        assert_eq!(s.layout(), first);
    }
}

#[test]
fn an_open_word_goes_on_nowhere_else() {
    for (typed, then) in [
        ("k", "এক"),
        ("ami", "আমি আমি"),
        ("ami", "আম"),
        ("ami", "আমি "),
        ("tumi ami", "আমি"),
        ("ami", ""),
    ] {
        let mut t = Screen::new(Layout::Phonetic);
        t.keys(typed);
        assert_eq!(t.s.apply(text_field(then)).composing, "", "{typed}, {then}");
    }
    let same = |between: &[Event]| {
        let mut t = Screen::new(Layout::Phonetic);
        t.keys("ami");
        t.s.apply(text_field(""));
        for e in between {
            t.s.apply(e.clone());
        }
        t.s.apply(text_field("আমি")).composing
    };
    assert_eq!(same(&[]), "আমি");
    assert_eq!(same(&[Event::Layout(Layout::Phonetic)]), "আমি");
    assert_eq!(same(&[Event::Layout(Layout::English)]), "");
    // Something else was written meanwhile.
    assert_eq!(same(&[Event::Key('k'), Event::Space]), "");
    // What is written in private stays there.
    let private = |private| Event::Field {
        field: Field::Text,
        private,
        capitals: Capitals::Sentences,
        before: "আমি".into(),
    };
    for first in [true, false] {
        let mut s = Session::new();
        s.apply(private(first));
        s.apply(Event::CursorMoved {
            before: String::new(),
            after: None,
        });
        "ami".chars().for_each(|c| drop(s.apply(Event::Key(c))));
        assert_eq!(s.apply(private(!first)).composing, "");
        assert_eq!(s.apply(private(first)).composing, "আমি");
    }
}

#[test]
fn switching_layout_keeps_the_word() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami").ev(Event::Layout(Layout::English)).keys("ok");
    assert_eq!(t.text(), "আমিok");
}

fn enter_field(s: &mut Session, field: Field) -> Output {
    s.apply(Event::Field {
        field,
        private: false,
        capitals: Capitals::Sentences,
        before: String::new(),
    })
}

#[test]
fn passwords_never_compose_bangla() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Phonetic));
    assert_eq!(enter_field(&mut s, Field::Password).layout, Layout::English);
    // Not even when asked.
    assert_eq!(
        s.apply(Event::Layout(Layout::Probhat)).layout,
        Layout::English
    );
    let r = s.apply(Event::Key('a'));
    assert_eq!((r.commit.as_str(), r.composing.as_str()), ("a", ""));
    assert!(r.candidates.is_empty());
    let r = enter_field(&mut s, Field::Text);
    assert_eq!(r.layout, Layout::Phonetic, "the user's layout comes back");
}

/// A browser's address bar is where people search, in Bangla too.
#[test]
fn address_bars_keep_the_users_layout() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Phonetic));
    assert_eq!(enter_field(&mut s, Field::Url).layout, Layout::Phonetic);
    s.apply(Event::Key('k'));
    assert_eq!(s.apply(Event::Key('h')).composing, "খ");
    // Another one chosen here is chosen everywhere, as in any field.
    let r = s.apply(Event::Layout(Layout::English));
    assert_eq!((r.commit.as_str(), r.layout), ("খ", Layout::English));
    let r = s.apply(Event::Key('a'));
    assert_eq!((r.commit.as_str(), r.composing.as_str()), ("a", ""));
    assert_eq!(enter_field(&mut s, Field::Text).layout, Layout::English);
}

/// E-mail addresses are in English, but a name can be looked up in Bangla.
#[test]
fn email_fields_begin_in_english_and_can_be_changed() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Probhat));
    assert_eq!(enter_field(&mut s, Field::Email).layout, Layout::English);
    assert_eq!(s.apply(Event::Key('k')).commit, "k");
    assert_eq!(
        s.apply(Event::Layout(Layout::Phonetic)).layout,
        Layout::Phonetic
    );
    assert_eq!(s.apply(Event::Key('k')).composing, "ক");
    // Only for this field.
    assert_eq!(enter_field(&mut s, Field::Email).layout, Layout::English);
    assert_eq!(enter_field(&mut s, Field::Text).layout, Layout::Probhat);
}

#[test]
fn number_fields_get_plain_digits() {
    let mut s = Session::new();
    let r = s.apply(Event::Field {
        field: Field::Number,
        private: false,
        capitals: Capitals::Sentences,
        before: String::new(),
    });
    assert_eq!(r.layout, Layout::Number);
    let got: String = "15.5"
        .chars()
        .map(|c| s.apply(Event::Key(c)).commit)
        .collect();
    assert_eq!(got, "15.5");
}

/// Some search boxes ask for a phone number and take a name too.
#[test]
fn number_fields_can_take_letters() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Phonetic));
    assert_eq!(enter_field(&mut s, Field::Number).layout, Layout::Number);
    assert_eq!(
        s.apply(Event::Layout(Layout::Phonetic)).layout,
        Layout::Phonetic
    );
    typed(&mut s, "ami");
    assert_eq!(s.apply(Event::Space).commit, "আমি ");
    // An app looking for a number knows only these digits, in every layout.
    for l in [Layout::Phonetic, Layout::Probhat, Layout::English] {
        s.apply(Event::Layout(l));
        typed(&mut s, "017");
        let out = s.apply(Event::Space);
        assert!(!s.before().contains('০'), "{}", s.before());
        assert_eq!(out.layout, l);
        assert_eq!(s.label(l, '1'), '1');
    }
    assert!(s.before().ends_with("017 "));
    // Back to the numbers, keeping what was being written.
    s.apply(Event::Layout(Layout::Phonetic));
    typed(&mut s, "ami");
    let out = s.apply(Event::Layout(Layout::Number));
    assert_eq!((out.layout, out.commit.as_str()), (Layout::Number, "আমি"));
    assert_eq!(s.apply(Event::Key('5')).commit, "5");
    // Every number field begins with numbers.
    s.apply(Event::Layout(Layout::English));
    assert_eq!(enter_field(&mut s, Field::Number).layout, Layout::Number);
    // And the choice there was for there.
    assert_eq!(enter_field(&mut s, Field::Text).layout, Layout::Phonetic);
    // Nowhere else is there a number layout to choose.
    assert_eq!(
        s.apply(Event::Layout(Layout::Number)).layout,
        Layout::Phonetic
    );
}

#[test]
fn decimals_and_times() {
    for (l, keys, want) in [
        (Layout::Phonetic, "15.5", "১৫.৫"),
        (Layout::Phonetic, "15.", "১৫।"),
        (Layout::Phonetic, "10:30", "১০:৩০"),
        (Layout::Phonetic, "du:kho", "দুঃখ"),
        (Layout::Probhat, "15.5", "১৫.৫"),
        (Layout::Probhat, "15. 5", "১৫। ৫"),
        (Layout::Probhat, "k.5", "ক।৫"),
        (Layout::English, "15.5", "15.5"),
    ] {
        let mut t = Screen::new(l);
        t.keys(keys);
        assert_eq!(t.text(), want, "{l:?} {keys}");
    }
}

#[test]
fn digit_setting() {
    for (d, l, want) in [
        (Digits::English, Layout::Phonetic, "15.5"),
        (Digits::English, Layout::Probhat, "15.5"),
        (Digits::Bangla, Layout::English, "১৫.৫"),
        (Digits::Auto, Layout::English, "15.5"),
    ] {
        let mut t = Screen::new(l);
        t.ev(Event::Digits(d)).keys("15.5");
        assert_eq!(t.text(), want, "{d:?} {l:?}");
    }
}

#[test]
fn picking_candidates() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ok");
    assert_eq!(t.s.candidates(), ["অক", "ok"]);
    t.ev(Event::Pick(1));
    assert_eq!((t.text().as_str(), t.comp.as_str()), ("ok ", ""));
    t.ev(Event::Pick(7));
    assert_eq!(t.text(), "ok ", "a stale tap does nothing");
}

#[test]
fn enter_commits_then_acts() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami").ev(Event::Enter { newline: false });
    assert_eq!(t.text(), "আমি");
    t.ev(Event::Enter { newline: true });
    assert_eq!(t.text(), "আমি\n");
}

#[test]
fn a_field_says_where_it_wants_capitals() {
    // Typed with a finger that takes every capital it is offered.
    let typed = |layout, capitals| {
        let mut t = Screen::new(layout);
        t.ev(Event::Field {
            field: Field::Text,
            private: false,
            capitals,
            before: String::new(),
        });
        for c in "ana (bo) lee-kim. ok".chars() {
            let up = t.s.wants_capital();
            t.ev(match c {
                ' ' => Event::Space,
                c if up => Event::Key(c.to_ascii_uppercase()),
                c => Event::Key(c),
            });
        }
        t.text()
    };
    let english = |c| typed(Layout::English, c);
    assert_eq!(english(Capitals::None), "ana (bo) lee-kim. ok");
    assert_eq!(english(Capitals::Sentences), "Ana (bo) lee-kim. Ok");
    assert_eq!(english(Capitals::Words), "Ana (Bo) Lee-kim. Ok");
    assert_eq!(english(Capitals::Letters), "ANA (BO) LEE-KIM. OK");
    assert_eq!(
        typed(Layout::Phonetic, Capitals::Words),
        typed(Layout::Phonetic, Capitals::None),
        "in Bangla a capital is another letter"
    );
}

#[test]
fn spoken_names_get_their_capitals() {
    for (capitals, want) in [
        (Capitals::Sentences, "Ana lee "),
        (Capitals::Words, "Ana Lee "),
        (Capitals::Letters, "ANA LEE "),
        (Capitals::None, "ana lee "),
    ] {
        let mut t = Screen::new(Layout::English);
        t.ev(Event::Field {
            field: Field::Text,
            private: false,
            capitals,
            before: String::new(),
        });
        t.ev(Event::Heard {
            text: "ana lee".into(),
            done: true,
        });
        assert_eq!(t.text(), want);
    }
}

#[test]
fn english_double_space_and_capitals() {
    let mut t = Screen::new(Layout::English);
    assert!(t.s.wants_capital());
    t.keys("Hi");
    assert!(!t.s.wants_capital());
    t.keys("  ");
    assert_eq!(t.text(), "Hi. ");
    assert!(t.s.wants_capital());
    t.keys(" ");
    assert_eq!(t.text(), "Hi.  ");
}

#[test]
fn double_space_only_when_the_user_typed_both() {
    let mut t = Screen::new(Layout::English);
    t.done = "Hi ".into();
    t.ev(Event::CursorMoved {
        after: None,
        before: "Hi ".into(),
    })
    .keys(" ");
    assert_eq!(t.text(), "Hi  ");
}

#[test]
fn hints_show_what_comes_next() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Phonetic));
    let at = |s: &Session, c: char| s.hint(c);
    assert_eq!(at(&s, 'k'), "ক");
    assert_eq!(at(&s, 'a'), "আ");
    s.apply(Event::Key('k'));
    assert_eq!(at(&s, 'h'), "খ");
    assert_eq!(at(&s, 'a'), "\u{09be}");
    s.apply(Event::Layout(Layout::English));
    assert_eq!(at(&s, 'k'), "");
}

#[test]
fn random_input_never_breaks() {
    let keys: Vec<char> = (' '..='~').collect();
    let mut seed = 0x9e37_79b9_7f4a_7c15u64;
    let mut next = |n: usize| {
        seed ^= seed << 13;
        seed ^= seed >> 7;
        seed ^= seed << 17;
        (seed % n as u64) as usize
    };
    for round in 0..3000 {
        let l = [Layout::Phonetic, Layout::Probhat, Layout::English][round % 3];
        let mut t = Screen::new(l);
        for _ in 0..80 {
            match next(15) {
                0..=6 => t.ev(Event::Key(keys[next(keys.len())])),
                7 | 8 => t.ev(Event::Backspace { selection: false }),
                9 => t.ev(Event::Space),
                10 => t.ev(Event::Text(
                    ["ক্ষ", "👩‍👩‍👧", "৳", "\u{200d}", "x"][next(5)].into(),
                )),
                11 => t.ev(Event::Restore),
                14 => t.turn(),
                12 => t.ev(Event::Heard {
                    text: ["", "ভালো আছি", "ok"][next(3)].into(),
                    done: next(2) == 0,
                }),
                _ => t.ev(Event::Pick(next(3) as u32)),
            };
            assert_eq!(t.comp, t.s.composing());
            assert!(!t.text().contains('\u{fffd}'));
        }
        // Backspacing to empty always returns to a clean state.
        let mut n = 0;
        while !t.text().is_empty() {
            t.ev(Event::Backspace { selection: false });
            n += 1;
            assert!(n < 2000, "stuck on {:?}", t.text());
        }
        assert_eq!(t.s, Screen::new(l).s);
    }
}

#[test]
fn agrees_with_a_second_avro_engine() {
    let (ours, theirs) = (
        obboy_core::avro::Avro::new(),
        rupantor::avro::AvroPhonetic::new(),
    );
    let keys: Vec<char> = "abcdefghijklmnopqrstuvwxyzDGIJNORSTUZ,`^."
        .chars()
        .collect();
    let mut seed = 88172645463325252u64;
    for _ in 0..20_000 {
        let mut w = String::new();
        for _ in 0..7 {
            seed ^= seed << 13;
            seed ^= seed >> 7;
            seed ^= seed << 17;
            w.push(keys[(seed % keys.len() as u64) as usize]);
        }
        if !w.contains("rrr") {
            assert_eq!(ours.convert(&w), theirs.convert(&w), "{w}");
        }
    }
}

fn typed(s: &mut Session, keys: &str) {
    for c in keys.chars() {
        s.apply(Event::Key(c));
    }
}

fn heard(s: &mut Session, text: &str, done: bool) -> Output {
    s.apply(Event::Heard {
        text: text.into(),
        done,
    })
}

#[test]
fn a_held_key_offers_its_conjuncts() {
    let s = Session::new();
    assert_eq!(s.conjuncts(Layout::Phonetic, 'k'), "ক্ষ ক্ত ক্র ক্ল ক্স");
    assert_eq!(s.conjuncts(Layout::Probhat, 'q'), "দ্ধ ন্দ দ্য দ্ব দ্র");
    assert_eq!(s.conjuncts(Layout::Phonetic, 'a'), "");
    assert_eq!(s.conjuncts(Layout::English, 'k'), "");
}

#[test]
fn a_conjunct_is_part_of_the_word() {
    let mut s = Session::new();
    typed(&mut s, "r");
    s.apply(Event::Text("ক্ষ".into()));
    assert_eq!(s.composing(), "রক্ষ");
    typed(&mut s, "a");
    assert_eq!(s.composing(), "রক্ষা");
    s.apply(Event::Layout(Layout::Probhat));
    typed(&mut s, " r");
    s.apply(Event::Text("ক্ষ".into()));
    typed(&mut s, "a");
    assert!(s.before().ends_with(" রক্ষা"));
}

#[test]
fn speech_shows_as_it_is_heard() {
    let mut s = Session::new();
    typed(&mut s, "ami");
    let o = heard(&mut s, "ভালো", false);
    assert_eq!((o.commit.as_str(), o.composing.as_str()), ("আমি", " ভালো"));
    let o = heard(&mut s, "ভালো আছি", false);
    assert_eq!((o.commit.as_str(), o.composing.as_str()), ("", " ভালো আছি"));
    let o = heard(&mut s, "ভালো আছি 5", true);
    assert_eq!(
        (o.commit.as_str(), o.composing.as_str()),
        (" ভালো আছি ৫ ", "")
    );
    // A full stop closes up.
    let o = s.apply(Event::Text("।".into()));
    assert_eq!((o.delete, o.commit.as_str()), (1, "।"));
    // Nothing more was heard.
    let o = heard(&mut s, "", true);
    assert_eq!(
        (o.delete, o.commit.as_str(), o.composing.as_str()),
        (0, "", "")
    );
}

#[test]
fn a_key_keeps_what_was_heard() {
    let mut s = Session::new();
    heard(&mut s, "ভালো", false);
    let o = s.apply(Event::Key('k'));
    assert_eq!((o.commit.as_str(), o.composing.as_str()), ("ভালো", "ক"));
}

#[test]
fn spoken_english_starts_with_a_capital() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::English));
    assert_eq!(heard(&mut s, "hello there", true).commit, "Hello there ");
    assert_eq!(heard(&mut s, "my friend", true).commit, "my friend ");
}

#[test]
fn a_backspace_can_be_taken_back() {
    let mut s = Session::new();
    typed(&mut s, "ami");
    let del = Event::Backspace { selection: false };
    s.apply(del.clone());
    assert_eq!(s.apply(Event::Restore).composing, "আমি");
    s.apply(Event::Space);
    s.apply(del.clone());
    s.apply(del);
    assert_eq!(s.apply(Event::Restore).commit, "ি");
    assert_eq!(s.before(), "আমি");
    // Only once.
    assert_eq!(s.apply(Event::Restore).commit, "");
}

#[test]
fn whole_words_back() {
    use obboy_core::cursor::words_back;
    let t = "আমি ভালো আছি। ";
    assert_eq!(words_back(t, 1), "আছি। ".encode_utf16().count());
    assert_eq!(words_back(t, 2), "ভালো আছি। ".encode_utf16().count());
    assert_eq!(words_back(t, 9), t.encode_utf16().count());
    assert_eq!(words_back("a b\n", 1), 1);
    assert_eq!(words_back("a b\n", 2), 2);
    assert_eq!(words_back("", 3), 0);
}

#[test]
fn likely_keys() {
    let mut s = Session::new();
    typed(&mut s, "k");
    // "kh" and "ka" are common, "kq" is not.
    assert!(s.unlikely('a').unwrap() + 32 < s.unlikely('q').unwrap());
    s.apply(Event::Field {
        field: Field::Password,
        private: false,
        capitals: Capitals::Sentences,
        before: String::new(),
    });
    assert_eq!(s.unlikely('a'), None);
}

/// Signs from a hold or from the symbol pages, in the middle of a word.
#[test]
fn a_sign_from_a_hold_is_part_of_the_word() {
    for (first, sign, rest, want) in [
        ("", "র\u{200d}্য", "ab", "র\u{200d}্যাব"),
        ("du", "ঃ", "kho", "দুঃখ"),
        ("ca", "ঁ", "d", "চাঁদ"),
        ("ho", "ৎ", "", "হৎ"),
        ("h", "ৎ", "", "হৎ"),
        ("ko", "ক্ষ", "", "কক্ষ"),
        ("k", "ক্ষ", "", "কক্ষ"),
    ] {
        let mut s = Session::new();
        typed(&mut s, first);
        s.apply(Event::Text(sign.into()));
        typed(&mut s, rest);
        s.apply(Event::Space);
        assert_eq!(s.before().trim_end(), want, "{first} {sign} {rest}");
    }
}
