//! The session and the engine together, with the word files the app ships.
use obboy_core::dict::Dict;
use obboy_core::user::User;
use obboy_core::{Assist, Capitals, Digits, Engine, Event, Field, Job, Layout, Output, Session};
use std::sync::OnceLock;

fn file(name: &str) -> Dict {
    static FILES: OnceLock<[&'static [u8]; 2]> = OnceLock::new();
    let all = FILES.get_or_init(|| {
        ["bn", "en"].map(|n| {
            let p = format!(
                "{}/../../android/app/src/main/assets/{n}.dict",
                env!("CARGO_MANIFEST_DIR")
            );
            &*std::fs::read(p).unwrap().leak()
        })
    });
    Dict::new(all[(name == "en") as usize]).unwrap()
}

/// A text field, a session, and an engine that answers when it is told to.
struct Phone {
    s: Session,
    e: Engine,
    text: String,
    out: Output,
    waiting: Vec<Job>,
    slow: bool,
}

impl Phone {
    fn new(layout: Layout) -> Phone {
        let mut s = Session::new();
        let out = s.apply(Event::Layout(layout));
        let e = Engine {
            bangla: Some(file("bn")),
            english: Some(file("en")),
            ..Engine::default()
        };
        let mut p = Phone {
            s,
            e,
            text: String::new(),
            out,
            waiting: vec![],
            slow: false,
        };
        p.ev(Event::Assist(Assist {
            suggest: true,
            smart: true,
            learn: true,
        }));
        p
    }

    fn ev(&mut self, e: Event) -> &mut Self {
        self.out = self.s.apply(e);
        let mut units = self.out.delete as usize;
        while units > 0 {
            units -= self.text.pop().map_or(units, char::len_utf16);
        }
        self.text.push_str(&self.out.commit);
        self.waiting.append(&mut self.out.jobs);
        if !self.slow {
            self.answer();
        }
        self
    }

    fn answer(&mut self) -> &mut Self {
        while !self.waiting.is_empty() {
            for j in std::mem::take(&mut self.waiting) {
                if let Some(r) = self.e.work(j) {
                    let slow = std::mem::replace(&mut self.slow, true);
                    self.ev(Event::Suggested(r));
                    self.slow = slow;
                }
            }
        }
        self
    }

    fn keys(&mut self, k: &str) -> &mut Self {
        for c in k.chars() {
            self.ev(match c {
                ' ' => Event::Space,
                '<' => Event::Backspace { selection: false },
                c => Event::Key(c),
            });
        }
        self
    }

    /// The phone is turned, and the app starts the same field again with the same text.
    fn turn(&mut self) -> &mut Self {
        let open = self.out.composing.clone();
        self.text += &open;
        let all: Vec<char> = self.text.chars().collect();
        self.ev(Event::Field {
            field: Field::Text,
            private: false,
            capitals: Capitals::Sentences,
            before: all[all.len().saturating_sub(64)..].iter().collect(),
        });
        assert_eq!(self.out.composing, open);
        self.text.truncate(self.text.len() - open.len());
        self
    }

    fn shows(&self) -> String {
        self.text.clone() + &self.out.composing
    }

    fn strip(&self) -> Vec<&str> {
        self.out.candidates.iter().map(String::as_str).collect()
    }
}

#[test]
fn the_word_files_are_sound() {
    for (d, words) in [
        (file("bn"), ["আমরা", "বাংলাদেশ", "র\u{200d}্যাব"]),
        (file("en"), ["hello", "don't", "bangladesh"]),
    ] {
        for w in words {
            let n = d.find(w).unwrap_or_else(|| panic!("{w} is missing"));
            assert_eq!(d.word(n.at), w);
        }
        assert!(d.find("আমরাা").is_none());
    }
    let whole = std::fs::read(format!(
        "{}/../../android/app/src/main/assets/bn.dict",
        env!("CARGO_MANIFEST_DIR")
    ))
    .unwrap();
    assert!(Dict::new(whole[..whole.len() / 2].to_vec().leak()).is_none());
    assert!(Dict::new(b"nonsense").is_none());
}

#[test]
fn space_takes_the_best_word() {
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("amra");
    assert_eq!(
        p.out.composing, "আম্রা",
        "the exact result is what you see while typing"
    );
    assert_eq!(p.strip()[0], "আমরা");
    assert!(p.strip().contains(&"আম্রা") && p.strip().contains(&"amra"));
    assert_eq!(p.keys(" ").text, "আমরা ");
}

#[test]
fn a_real_word_spelt_exactly_is_not_taken_away_lightly() {
    let mut p = Phone::new(Layout::Phonetic);
    // The word file knows a more common word close to each of the first three.
    for (typed, want) in [("asbo", "আসব"), ("basa", "বাসা"), ("mane", "মানে")]
    {
        p.keys(typed);
        assert_eq!(p.strip()[0], want, "{typed}");
        assert!(p.strip().len() > 2, "the others are still offered");
        p.keys(" ");
    }
    // A word nobody uses gives way as before: what was typed is hardly what was meant.
    for (typed, want) in [("chok", "চোখ"), ("taka", "টাকা")] {
        p.keys(typed);
        assert_eq!(p.strip()[0], want, "{typed}");
        p.keys(" ");
    }
}

#[test]
fn double_letters_and_silent_ones() {
    for (typed, want) in [
        ("bishshobidyaloy", "বিশ্ববিদ্যালয়"),
        ("bisshobiddaloy", "বিশ্ববিদ্যালয়"),
        ("icche", "ইচ্ছে"),
        ("dokkhin", "দক্ষিণ"),
        ("sahajjo", "সাহায্য"),
    ] {
        let mut p = Phone::new(Layout::Phonetic);
        assert_eq!(
            p.keys(typed).strip()[0],
            want.replace("য\u{9bc}", "\u{9df}")
        );
    }
}

#[test]
fn classic_takes_the_exact_word() {
    let mut p = Phone::new(Layout::Phonetic);
    p.ev(Event::Assist(Assist {
        suggest: true,
        smart: false,
        learn: true,
    }))
    .keys("amra");
    assert_eq!(p.strip()[0], "আম্রা");
    assert!(p.strip().contains(&"আমরা"));
    assert_eq!(p.keys(" ").text, "আম্রা ");
}

#[test]
fn punctuation_stays_with_the_word() {
    let mut p = Phone::new(Layout::Phonetic);
    assert_eq!(p.keys("taka. ").text, "টাকা। ");
    assert_eq!(p.keys("(amra) ").text, "টাকা। (আমরা) ");
    assert_eq!(p.keys("15.5 ").text, "টাকা। (আমরা) ১৫.৫ ");
}

#[test]
fn backspace_undoes_a_correction_and_it_stays_undone() {
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("amra <");
    assert_eq!((p.text.as_str(), p.out.composing.as_str()), ("", "আম্রা"));
    assert_eq!(p.strip()[0], "আম্রা");
    assert_eq!(p.keys(" ").text, "আম্রা ");
    assert_eq!(p.keys("amra <").turn().keys(" ").text, "আম্রা আম্রা ");

    let mut p = Phone::new(Layout::English);
    assert_eq!(p.keys("teh ").text, "the ");
    assert_eq!(p.keys("<").text, "teh");
    assert_eq!(p.keys(" ").text, "teh ");
}

#[test]
fn picking_a_word() {
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("ok");
    let i = p.strip().iter().position(|w| *w == "ok").unwrap();
    assert_eq!(p.ev(Event::Pick(i as u32)).text, "ok ");
    assert_eq!(p.keys(". ").text, "ok। ", "the full stop closes up");

    let mut p = Phone::new(Layout::English);
    p.keys("becau");
    let i = p.strip().iter().position(|w| *w == "because").unwrap();
    assert_eq!(p.ev(Event::Pick(i as u32)).text, "because ");
}

#[test]
fn english() {
    let mut p = Phone::new(Layout::English);
    for (typed, want) in [
        ("i ", "I "),
        ("dont ", "don't "),
        ("im ", "I'm "),
        ("recieve ", "receive "),
        ("becuase ", "because "),
        ("Teh ", "The "),
        ("hello ", "hello "),
        ("monday ", "Monday "),
        ("dhaka ", "Dhaka "),
        // Not clear enough, or perhaps a name: left alone.
        ("Rahim ", "Rahim "),
        ("xqzt ", "xqzt "),
        ("teh,", "the,"),
        // Bangla in English letters.
        ("ami ", "ami "),
        ("vai ", "vai "),
        ("kemon ", "kemon "),
        ("a.b@teh.com ", "a.b@teh.com "),
    ] {
        p.text.clear();
        p.ev(Event::CursorMoved {
            before: String::new(),
            after: None,
        });
        assert_eq!(p.keys(typed).text, want);
    }
}

#[test]
fn probhat_offers_but_never_changes() {
    let mut p = Phone::new(Layout::Probhat);
    p.keys("bavl");
    let typed = p.text.clone();
    assert_eq!(p.strip()[0], typed);
    assert!(p.keys(" ").text.starts_with(&typed));
    p.text.clear();
    p.ev(Event::CursorMoved {
        before: String::new(),
        after: None,
    })
    .keys("vmr");
    assert_eq!(p.text, "আমর");
    let i = p
        .strip()
        .iter()
        .position(|w| *w == "আমরা")
        .expect("a longer word");
    assert_eq!(p.ev(Event::Pick(i as u32)).text, "আমরা ");
}

#[test]
fn the_word_before_matters() {
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("apni kemon ");
    assert!(p.out.next, "guesses the next word");
    let i = p
        .strip()
        .iter()
        .position(|w| *w == "আছেন")
        .expect("how are you");
    assert_eq!(p.ev(Event::Pick(i as u32)).text, "আপনি কেমন আছেন ");
}

#[test]
fn a_finished_word_gets_offers_when_tapped() {
    let mut p = Phone::new(Layout::Phonetic);
    p.text = "আমি পরিক্ষা".into();
    p.ev(Event::CursorMoved {
        before: p.text.clone(),
        after: Some(' '),
    });
    let i = p
        .strip()
        .iter()
        .position(|w| *w == "পরীক্ষা")
        .expect("the right spelling");
    assert_eq!(
        p.ev(Event::Pick(i as u32)).text,
        "আমি পরীক্ষা",
        "there is a space already"
    );
    p.ev(Event::CursorMoved {
        before: "আমি পরি".into(),
        after: Some('ক'),
    });
    assert!(p.strip().is_empty(), "nothing inside a word");
}

#[test]
fn it_learns_from_use_and_forgets_a_mistake() {
    let mut p = Phone::new(Layout::Phonetic);
    assert_ne!(p.keys("jhontu").strip()[0], "ঝন্টু");
    p.keys(" <");
    for _ in 0..3 {
        p.keys(" jhonTu ");
    }
    p.keys("jhontu");
    assert_eq!(p.strip()[0], "ঝন্টু");
    let kept = p.e.user.save().unwrap();
    assert!(p.e.user.save().is_none(), "nothing new to keep");
    p.e.user = User::load(&kept);
    assert_eq!(
        p.keys("<u").strip()[0],
        "ঝন্টু",
        "still known after a restart"
    );
    p.e.user = User::load(b"obboy 1\nw\tbroken\np\nw\ta\tb\tc\td");
    assert!(p.e.user.is_empty());
}

#[test]
fn nothing_in_private_fields() {
    for (field, private) in [
        (Field::Password, false),
        (Field::Password, true),
        (Field::Text, true),
        (Field::Url, true),
        (Field::Email, true),
        (Field::Number, true),
    ] {
        for layout in [Layout::Phonetic, Layout::Probhat, Layout::English] {
            let mut p = Phone::new(layout);
            p.slow = true;
            p.ev(Event::Field {
                field,
                private,
                capitals: Capitals::Sentences,
                before: "আমি".into(),
            });
            p.waiting.clear();
            p.keys("amra teh <<x ").ev(Event::CursorMoved {
                before: "আমি আমরা".into(),
                after: None,
            });
            p.keys("ami")
                .ev(Event::Pick(0))
                .ev(Event::Enter { newline: true });
            assert!(
                p.waiting.is_empty(),
                "{layout:?} in {field:?} asked for something"
            );
            assert!(!p.out.next);
        }
    }
}

/// Addresses in English are typed as they are. Bangla is a search there, and gets the same help
/// as anywhere, but what is looked for or opened is never learnt.
#[test]
fn address_fields_help_in_bangla_and_learn_nothing() {
    for field in [Field::Url, Field::Email, Field::Number] {
        let enter = |p: &mut Phone, layout| {
            p.ev(Event::Field {
                field,
                private: false,
                capitals: Capitals::Sentences,
                before: String::new(),
            });
            p.text.clear();
            p.ev(Event::Layout(layout));
        };
        let mut p = Phone::new(Layout::Phonetic);
        enter(&mut p, Layout::Phonetic);
        p.keys("amra taka ");
        assert_eq!(p.text, "আমরা টাকা ");
        for _ in 0..3 {
            p.keys("jhonTu ");
        }
        p.keys("ami").ev(Event::Pick(0));
        assert!(p.e.user.is_empty(), "{field:?} was learnt from");

        let mut p = Phone::new(Layout::English);
        enter(&mut p, Layout::English);
        p.keys("teh ");
        assert_eq!(p.text, "teh ", "addresses are not corrected");
        assert!(p.strip().is_empty());
        assert!(p.e.user.is_empty());
    }
}

#[test]
fn late_answers() {
    let mut p = Phone::new(Layout::Phonetic);
    p.slow = true;
    // Space came first: the exact word goes in, and is put right a moment later.
    p.keys("amra ");
    assert_eq!(p.text, "আম্রা ");
    p.answer();
    assert_eq!(p.text, "আমরা ");
    // The next word has begun: too late.
    p.keys("apni k").answer();
    assert_eq!(p.shows(), "আমরা আপ্নি ক");
    // So has the message been sent.
    p.keys(" taka").ev(Event::Enter { newline: false }).answer();
    assert!(p.text.ends_with("তাকা"));
    // An old answer never replaces a new one.
    let mut p = Phone::new(Layout::Phonetic);
    p.slow = true;
    p.keys("am");
    let old = std::mem::take(&mut p.waiting);
    p.keys("ra").answer();
    p.waiting = old;
    p.answer();
    assert_eq!(p.strip()[0], "আমরা");
}

/// Turning the phone in the middle of a word. The phone says anew what help is wanted, as it does for every field.
#[test]
fn a_word_is_helped_after_the_phone_is_turned() {
    let help = |smart| {
        Event::Assist(Assist {
            suggest: true,
            smart,
            learn: true,
        })
    };
    let mut p = Phone::new(Layout::Phonetic);
    assert!(!p.keys("amr").turn().strip().is_empty());
    assert_eq!(p.ev(help(true)).keys("a ").text, "আমরা ");
    // Autocorrect turned on and off in the middle of a word counts for this word.
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("amra").ev(help(false));
    assert_eq!(p.strip()[0], "আম্রা");
    assert_eq!(p.keys(" ").text, "আম্রা ");
    p.keys("amra").ev(help(true));
    assert_eq!(p.strip()[0], "আমরা");
    assert_eq!(p.keys(" ").text, "আম্রা আমরা ");
}

#[test]
fn rude_words_are_not_offered() {
    let mut p = Phone::new(Layout::English);
    p.keys("fuc");
    assert!(p.strip().iter().all(|w| !w.starts_with("fuck")));
    p.text.clear();
    p.ev(Event::CursorMoved {
        before: String::new(),
        after: None,
    });
    assert_eq!(p.keys("fuck ").text, "fuck ", "but nobody is corrected");
}

#[test]
fn no_word_is_lost_whatever_happens() {
    let mut seed = 7u64;
    let mut next = |n: u64| {
        seed = seed
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        (seed >> 33) % n
    };
    for layout in [Layout::Phonetic, Layout::Probhat, Layout::English] {
        let mut p = Phone::new(layout);
        for _ in 0..1500 {
            p.slow = next(3) == 0;
            if next(40) == 0 {
                p.turn();
            }
            let e = match next(24) {
                0..=14 => Event::Key(b"amraobTksht.i,'k5"[next(17) as usize] as char),
                15..=17 => Event::Space,
                18 | 19 => Event::Backspace { selection: false },
                20 => Event::Pick(next(5) as u32),
                21 => Event::Text("😀".into()),
                22 => Event::Digits(Digits::Auto),
                _ => Event::Enter { newline: true },
            };
            p.ev(e);
            // The session's idea of the text and the real text never part.
            let known: String = p
                .text
                .chars()
                .rev()
                .take(20)
                .collect::<Vec<_>>()
                .into_iter()
                .rev()
                .collect();
            assert!(p.s.before().ends_with(&known) || known.ends_with(p.s.before()));
        }
    }
}

/// The correction belonged to the word before the change of language.
#[test]
fn a_backspace_after_changing_the_layout_only_erases() {
    let mut p = Phone::new(Layout::Phonetic);
    p.keys("amra").ev(Event::Layout(Layout::English));
    assert_eq!(p.text, "আমরা");
    p.ev(Event::Backspace { selection: false });
    assert_eq!(p.shows(), "আমর");
}
