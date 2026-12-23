//! The state machine, tested through a model of a text field.
use obboy_core::{Digits, Event, Field, Layout, Session};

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
        before: String::new(),
    });
    assert!(r.commit.is_empty() && r.composing.is_empty() && r.delete == 0);
    assert_eq!(t.s.composing(), "");
}

#[test]
fn switching_layout_keeps_the_word() {
    let mut t = Screen::new(Layout::Phonetic);
    t.keys("ami").ev(Event::Layout(Layout::English)).keys("ok");
    assert_eq!(t.text(), "আমিok");
}

#[test]
fn email_url_password_never_compose_bangla() {
    for f in [Field::Email, Field::Url, Field::Password] {
        let mut s = Session::new();
        s.apply(Event::Layout(Layout::Phonetic));
        let r = s.apply(Event::Field {
            field: f,
            private: false,
            before: String::new(),
        });
        assert_eq!(r.layout, Layout::English);
        let r = s.apply(Event::Key('a'));
        assert_eq!((r.commit.as_str(), r.composing.as_str()), ("a", ""));
        assert!(r.candidates.is_empty());
        let r = s.apply(Event::Field {
            field: Field::Text,
            private: false,
            before: String::new(),
        });
        assert_eq!(r.layout, Layout::Phonetic, "the user's layout comes back");
    }
}

#[test]
fn a_layout_chosen_inside_a_url_does_not_outlive_it() {
    let mut s = Session::new();
    s.apply(Event::Layout(Layout::Probhat));
    s.apply(Event::Field {
        field: Field::Url,
        private: false,
        before: String::new(),
    });
    s.apply(Event::Layout(Layout::Phonetic));
    let r = s.apply(Event::Key('k'));
    assert_eq!(r.commit, "k", "an address field never composes");
    let r = s.apply(Event::Field {
        field: Field::Text,
        private: false,
        before: String::new(),
    });
    assert_eq!(r.layout, Layout::Probhat);
}

#[test]
fn number_fields_get_plain_digits() {
    let mut s = Session::new();
    let r = s.apply(Event::Field {
        field: Field::Number,
        private: false,
        before: String::new(),
    });
    assert_eq!(r.layout, Layout::Number);
    let got: String = "15.5"
        .chars()
        .map(|c| s.apply(Event::Key(c)).commit)
        .collect();
    assert_eq!(got, "15.5");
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
            match next(12) {
                0..=6 => t.ev(Event::Key(keys[next(keys.len())])),
                7 | 8 => t.ev(Event::Backspace { selection: false }),
                9 => t.ev(Event::Space),
                10 => t.ev(Event::Text(
                    ["ক্ষ", "👩‍👩‍👧", "৳", "\u{200d}", "x"][next(5)].into(),
                )),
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
