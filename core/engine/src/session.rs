use unicode_segmentation::UnicodeSegmentation;

use crate::engine::{is_letter, Ask, Job, Reply};
use crate::suggest::Script;
use crate::{avro::Avro, conjunct, probhat, touch};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Layout {
    Phonetic = 0,
    Probhat = 1,
    English = 2,
    /// Number, phone and date fields, and only there to be chosen.
    Number = 3,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Field {
    Text = 0,
    Email = 1,
    Url = 2,
    Password = 3,
    Number = 4,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Digits {
    /// Bangla digits in Bangla layouts, English digits in English.
    Auto = 0,
    Bangla = 1,
    English = 2,
}

#[derive(Clone, Debug)]
pub enum Event {
    /// A key, named by what it types on a US computer keyboard.
    Key(char),
    /// Text that no layout should change: symbols, conjuncts, emoji.
    Text(String),
    Space,
    Enter {
        /// True if Enter writes a new line, false if the app runs an action.
        newline: bool,
    },
    Backspace {
        /// True if text is selected, so Backspace removes that.
        selection: bool,
    },
    /// The user or the app moved the cursor. `before` is the text left of it.
    CursorMoved {
        before: String,
        /// The character right of it, if there is one.
        after: Option<char>,
    },
    /// A field starts. If it is the one that just ended, because the phone was turned, the layout chosen in it
    /// stays, and the word that was open comes back as composing text. It stands in `before` already.
    Field {
        field: Field,
        /// Incognito: no suggestions, no learning.
        private: bool,
        capitals: Capitals,
        before: String,
    },
    Layout(Layout),
    Digits(Digits),
    /// A tap on the suggestion strip.
    Pick(u32),
    Assist(Assist),
    /// What the phone heard so far. `done` when it will not change its mind any more.
    Heard {
        text: String,
        done: bool,
    },
    /// Takes back the last Backspace.
    Restore,
    /// What came of a [`Job::Suggest`].
    Suggested(Reply),
}

/// Where a field wants capitals. Only English has them.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Capitals {
    None = 0,
    #[default]
    Sentences = 1,
    /// Names.
    Words = 2,
    /// Codes.
    Letters = 3,
}

/// How much help the user wants. Without the engine it is all off.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Assist {
    pub suggest: bool,
    /// Space takes the best word rather than the exact one.
    pub smart: bool,
    pub learn: bool,
}

/// What the phone must do, in this order: finish, replace selection, delete,
/// commit, set composing.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Output {
    /// Leave the composing text as it is and stop composing.
    pub finish: bool,
    pub replace_selection: bool,
    /// Nothing is known about the text: send a real Delete key.
    pub delete_key: bool,
    /// UTF-16 units to delete before the cursor.
    pub delete: u32,
    /// Replaces the composing text, if any.
    pub commit: String,
    pub composing: String,
    pub candidates: Vec<String>,
    /// The candidates are guesses at the next word. Nothing was typed yet.
    pub next: bool,
    /// The layout to show now. A field can force one.
    pub layout: Layout,
    /// Work for the engine, on another thread. It holds typed text, so it is never logged.
    pub jobs: Vec<Job>,
}

/// Longest word kept as composing text. Nobody types this; a stuck key might.
const MAX_KEYS: usize = 96;
/// How much finished text the core remembers, in characters.
const MAX_BEFORE: usize = 64;
/// So much of it must be the same for a field to be the same. The phone counts emoji double.
const SAME: usize = 32;

const JOINERS: [char; 2] = ['\u{200c}', '\u{200d}'];

pub struct Session {
    avro: Avro,
    st: State,
    /// What the last Backspace took: the keys as they were, or finished text.
    /// It is no part of what the session knows, so two sessions may differ in it.
    erased: Option<(String, String)>,
    /// What the last field may need again, until something else is written. No part of it either.
    left: Option<Left>,
}

/// Turning the phone makes most apps build their page anew, and the field with it.
struct Left {
    field: Field,
    private: bool,
    /// The layout chosen in it, where it does not begin with the person's own.
    here: Option<Layout>,
    /// What stood before the cursor, with the open word.
    text: String,
    /// The open word, if there was one.
    keys: String,
    held: String,
}

#[derive(Debug, PartialEq)]
struct State {
    /// The layout the user chose, kept while a field forces another.
    chosen: Layout,
    /// Chosen in an e-mail field, for as long as it lasts.
    here: Option<Layout>,
    field: Field,
    private: bool,
    capitals: Capitals,
    digits: Digits,
    /// Latin keys of the word being composed.
    keys: String,
    composing: String,
    /// Finished text just left of the cursor, as far as we know it.
    before: String,
    /// The character right of the cursor.
    after: Option<char>,
    /// The last event was a space the user typed.
    typed_space: bool,
    assist: Assist,
    /// Counts what was asked of the engine, so that a late answer is recognised.
    serial: u32,
    /// What the strip shows. The first is what Space takes, if `answered` is `serial`.
    offers: Vec<String>,
    answered: u32,
    next: bool,
    /// Typed letters the user insisted on by undoing a correction.
    held: String,
    undo: Option<Undo>,
    late: Option<Undo>,
    /// The last space came with a picked word, so a full stop takes its place.
    own_space: bool,
    /// The composing text was spoken, not typed.
    heard: bool,
}

/// A word that was put in for another.
#[derive(Clone, Debug, PartialEq)]
struct Undo {
    /// The letters as typed.
    keys: String,
    /// What stands in the text now, with the space after it.
    put: String,
    word: String,
    before: Option<String>,
}

/// Would a letter after `before` begin a word? An opening quote or bracket belongs to it.
fn starts_word(before: &str) -> bool {
    let t = before.trim_end_matches(['(', '[', '{', '"', '\'', '“', '‘']);
    t.is_empty() || t.ends_with(char::is_whitespace)
}

impl PartialEq for Session {
    fn eq(&self, o: &Self) -> bool {
        self.st == o.st
    }
}

impl std::fmt::Debug for Session {
    /// Never prints typed text.
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "Session({:?}, {:?})", self.layout(), self.st.field)
    }
}

impl Default for Session {
    fn default() -> Self {
        Self::new()
    }
}

impl Session {
    pub fn new() -> Self {
        Session {
            avro: Avro::new(),
            erased: None,
            left: None,
            st: State {
                chosen: Layout::Phonetic,
                here: None,
                field: Field::Text,
                private: false,
                capitals: Capitals::default(),
                digits: Digits::Auto,
                keys: String::new(),
                composing: String::new(),
                before: String::new(),
                after: None,
                typed_space: false,
                assist: Assist::default(),
                serial: 0,
                offers: Vec::new(),
                answered: 0,
                next: false,
                held: String::new(),
                undo: None,
                late: None,
                own_space: false,
                heard: false,
            },
        }
    }

    pub fn composing(&self) -> &str {
        &self.st.composing
    }

    /// Finished text left of the cursor, as far as it is known. For tests.
    #[doc(hidden)]
    pub fn before(&self) -> &str {
        &self.st.before
    }

    /// The layout in force: a field may override the user's choice.
    pub fn layout(&self) -> Layout {
        match self.st.field {
            // An address bar is where people search, in Bangla too.
            Field::Text | Field::Url => self.st.chosen,
            // A phone number, or a name after all.
            Field::Number => self.st.here.unwrap_or(Layout::Number),
            Field::Email => self.st.here.unwrap_or(Layout::English),
            Field::Password => Layout::English,
        }
    }

    pub fn wants_capital(&self) -> bool {
        self.layout() == Layout::English
            && self.st.field == Field::Text
            && match self.st.capitals {
                Capitals::None => false,
                Capitals::Sentences => {
                    let b = &self.st.before;
                    let t = b.trim_end_matches(' ');
                    t.is_empty()
                        || t.ends_with('\n')
                        || (t.len() < b.len() && t.ends_with(['.', '!', '?', '।']))
                }
                Capitals::Words => starts_word(&self.st.before),
                Capitals::Letters => true,
            }
    }

    /// What the strip shows: the engine's words, or the strict result and the keys as typed.
    pub fn candidates(&self) -> Vec<String> {
        let st = &self.st;
        if self.helps() {
            return st.offers.clone();
        }
        if st.keys.is_empty() {
            return Vec::new();
        }
        let mut c = vec![st.composing.clone()];
        if st.keys != st.composing {
            c.push(st.keys.clone());
        }
        c
    }

    /// Never in password, incognito and number fields. Addresses in English are left as typed.
    fn helps(&self) -> bool {
        self.st.assist.suggest && self.has_words() && !self.st.private
    }

    fn has_words(&self) -> bool {
        match self.st.field {
            Field::Text => true,
            Field::Url | Field::Email | Field::Number => {
                matches!(self.layout(), Layout::Phonetic | Layout::Probhat)
            }
            Field::Password => false,
        }
    }

    /// The small Bangla hint on a phonetic key: what it would produce next.
    pub fn hint(&self, key: char) -> String {
        if self.layout() != Layout::Phonetic || !key.is_ascii_alphabetic() {
            return String::new();
        }
        self.avro.hint(&self.st.keys, key)
    }

    /// What a key shows and types in `layout`.
    pub fn label(&self, layout: Layout, key: char) -> char {
        match layout {
            Layout::Number => key,
            Layout::Probhat => self.digit(layout, probhat::map(key).unwrap_or(key)),
            Layout::Phonetic if key == '.' => '।',
            _ => self.digit(layout, key),
        }
    }

    pub fn apply(&mut self, event: Event) -> Output {
        let mut out = Output {
            finish: false,
            replace_selection: false,
            delete_key: false,
            delete: 0,
            commit: String::new(),
            composing: String::new(),
            candidates: Vec::new(),
            next: false,
            layout: Layout::Phonetic,
            jobs: Vec::new(),
        };
        if let Event::Suggested(r) = event {
            self.suggested(r, &mut out);
            return self.finish(out);
        }
        let undo = self.st.undo.take();
        let own_space = std::mem::take(&mut self.st.own_space);
        let erased = self.erased.take();
        self.st.late = None;
        let writes = !matches!(
            event,
            Event::Field { .. }
                | Event::CursorMoved { .. }
                | Event::Layout(_)
                | Event::Digits(_)
                | Event::Assist(_)
        );
        if writes {
            self.left = None;
        }
        if self.st.heard && !matches!(event, Event::Heard { .. }) {
            // What was heard so far stays.
            self.st.heard = false;
            self.flush(&mut out);
            if matches!(event, Event::Backspace { .. }) {
                return self.finish(out);
            }
        }
        let space_before = std::mem::take(&mut self.st.typed_space);
        let mut quiet = false;
        match event {
            Event::Key(c) => {
                if own_space {
                    self.close_up(c, &mut out);
                }
                self.key(c, &mut out);
            }
            Event::Text(t) => {
                if let (true, Some(c)) = (own_space, t.chars().next()) {
                    self.close_up(c, &mut out);
                }
                match conjunct::keys(&t) {
                    // Part of the word, so a vowel can still follow it.
                    Some(keys) if self.layout() == Layout::Phonetic => {
                        // These two sit on the letter before. Anything else would join it.
                        let sits = matches!(keys, ":" | "^");
                        let apart = self.st.keys.ends_with('o');
                        if !sits && !apart && self.st.composing.ends_with(is_consonant) {
                            self.st.keys.push('o');
                        }
                        self.st.keys.push_str(keys);
                        self.compose();
                    }
                    Some(_) => self.write(&t, &mut out),
                    None => {
                        self.settle(&mut out);
                        self.write(&t, &mut out);
                    }
                }
            }
            Event::Space => self.space(space_before, &mut out),
            Event::Enter { newline } => {
                self.settle(&mut out);
                if newline {
                    self.write("\n", &mut out);
                }
            }
            Event::Backspace { selection } => match undo {
                Some(u) if !selection => self.take_back(u, &mut out),
                _ => self.backspace(selection, &mut out),
            },
            Event::CursorMoved { before, after } => {
                out.finish = !self.st.composing.is_empty();
                self.clear();
                self.remember(before);
                self.st.after = after;
            }
            Event::Field {
                field,
                private,
                capitals,
                before,
            } => {
                // The old field already owns whatever was composing in it.
                let text = self.st.before.clone() + &self.st.composing;
                // An empty field is never known again.
                if !text.is_empty() && (!self.st.keys.is_empty() || self.st.here.is_some()) {
                    self.left = Some(Left {
                        field: self.st.field,
                        private: self.st.private,
                        here: self.st.here,
                        text,
                        keys: std::mem::take(&mut self.st.keys),
                        held: std::mem::take(&mut self.st.held),
                    });
                }
                self.clear();
                self.st.field = field;
                self.st.private = private || field == Field::Password;
                self.st.capitals = capitals;
                self.st.here = None;
                self.remember(before);
                self.st.after = None;
                self.st.held.clear();
                self.st.offers.clear();
                quiet = !self.go_on();
            }
            Event::Layout(l) => {
                self.settle(&mut out);
                // Backspace is for the new layout now.
                self.st.undo = None;
                match self.st.field {
                    Field::Number => self.st.here = Some(l),
                    _ if l == Layout::Number => {}
                    Field::Text | Field::Url => self.st.chosen = l,
                    Field::Email => self.st.here = Some(l),
                    Field::Password => {}
                }
            }
            Event::Digits(d) => {
                if d != self.st.digits {
                    self.flush(&mut out);
                }
                self.st.digits = d;
            }
            Event::Pick(i) => self.pick(i as usize, &mut out),
            Event::Assist(a) => {
                self.st.assist = a;
                quiet = self.st.keys.is_empty();
            }
            Event::Heard { text, done } => {
                quiet = !done;
                self.hear(&text, done, &mut out);
            }
            Event::Restore => {
                if let Some((keys, text)) = erased {
                    if keys.is_empty() {
                        self.write(&text, &mut out);
                    } else {
                        self.st.keys = keys;
                        self.compose();
                    }
                }
            }
            Event::Suggested(_) => {}
        }
        // Only a space can still be reached over. After Enter the text may be gone already.
        self.st.late = self.st.late.take().filter(|u| u.put.ends_with(' '));
        if self.helps() {
            if quiet {
                self.st.serial += 1;
            } else if self.st.late.is_none() {
                self.ask(&mut out);
            }
        }
        self.finish(out)
    }

    fn finish(&self, mut out: Output) -> Output {
        out.composing.clone_from(&self.st.composing);
        out.candidates = self.candidates();
        out.next = self.helps() && self.st.next;
        out.layout = self.layout();
        out
    }

    // ---- Suggestions ----

    /// The finished word that ends at the cursor, if the cursor is not inside it.
    fn fragment(&self) -> &str {
        let b = &self.st.before;
        if !self.st.keys.is_empty() || self.st.after.is_some_and(is_letter) {
            return "";
        }
        let bangla = b.chars().next_back().is_some_and(|c| !c.is_ascii());
        let word = last_word(b, |c| is_letter(c) && c.is_ascii() != bangla);
        // Part of an address, a file name or a number is not a word.
        let glued = b[..b.len() - word.len()].chars().next_back();
        match glued {
            Some(c)
                if c.is_alphanumeric() || matches!(c, '@' | '.' | '_' | '#' | '\\' | '&' | '=') =>
            {
                ""
            }
            _ if word.ends_with('\'') => "",
            _ => word.trim_start_matches('\''),
        }
    }

    /// The word before the one being typed, if they are in one sentence.
    fn previous(&self, fragment: usize) -> Option<String> {
        let b = &self.st.before;
        let b = b[..b.len() - fragment].trim_end_matches(' ');
        let w = last_word(b, is_letter);
        (!w.is_empty()).then(|| w.to_lowercase())
    }

    fn script(&self, word: &str) -> Script {
        match word.chars().next() {
            Some(c) if !c.is_ascii() => Script::Bangla,
            Some(_) => Script::English,
            None if self.layout() == Layout::English => Script::English,
            None => Script::Bangla,
        }
    }

    fn ask(&mut self, out: &mut Output) {
        self.st.serial += 1;
        let serial = self.st.serial;
        let smart = self.st.assist.smart;
        let ask = if self.st.keys.is_empty() {
            let word = self.fragment().to_owned();
            let before = self.previous(word.len());
            if word.is_empty() && (before.is_none() || !self.st.before.ends_with(' ')) {
                return self.offer(Vec::new(), false);
            }
            Ask {
                script: self.script(&word),
                // An old word is offered help, but never changed behind the user's back.
                smart: smart && self.layout() == Layout::English && self.st.held != word,
                exact: word.clone(),
                keys: word,
                before,
                head: String::new(),
                tail: String::new(),
            }
        } else {
            let keys = &self.st.keys;
            let of_word = |c: char| c.is_ascii_alphabetic() || matches!(c, '`' | '^');
            let start = keys.find(of_word);
            let end = keys.rfind(of_word).map(|i| i + 1);
            let (Some(start), Some(end)) = (start, end) else {
                return self.offer(self.plain(), false);
            };
            let core = &keys[start..end];
            if !core.chars().all(|c| of_word(c) || matches!(c, ',' | ':')) {
                return self.offer(self.plain(), false);
            }
            Ask {
                script: Script::Latin,
                smart: smart && self.st.held != *keys,
                exact: self.avro.convert(core),
                before: self.previous(0),
                head: self.convert(&keys[..start]),
                tail: self.convert(&keys[end..]),
                keys: core.to_owned(),
            }
        };
        out.jobs.push(Job::Suggest(serial, ask));
    }

    fn plain(&self) -> Vec<String> {
        vec![self.st.composing.clone(), self.st.keys.clone()]
    }

    fn offer(&mut self, offers: Vec<String>, next: bool) {
        self.st.offers = offers;
        self.st.next = next;
        self.st.answered = self.st.serial;
    }

    fn suggested(&mut self, r: Reply, out: &mut Output) {
        if r.serial != self.st.serial || !self.helps() {
            return;
        }
        self.offer(r.offers, r.next);
        // The user was quicker than the engine. Nothing was typed since, so it is not too late.
        if let Some(mut late) = self.st.late.take() {
            let word = self.st.offers.first().cloned();
            if let (Some(word), true) = (word, self.st.before.ends_with(&late.put)) {
                if word.clone() + " " != late.put {
                    self.erase(late.put.len(), out);
                    self.learnt(Job::Unlearn(late.before.clone(), late.word), out);
                    self.learn(late.before.clone(), &word, false, out);
                    late.put = word.clone() + " ";
                    late.word = word;
                    let put = late.put.clone();
                    self.write(&put, out);
                    self.st.undo = Some(late);
                }
            }
            self.ask(out);
        }
    }

    /// The word is done: put in the best one, and learn it.
    fn settle(&mut self, out: &mut Output) {
        if !self.helps() {
            return self.flush(out);
        }
        self.st.held.clear();
        let ready = self.st.answered == self.st.serial && !self.st.next;
        let best = self.st.offers.first().filter(|_| ready).cloned();
        if self.st.keys.is_empty() {
            let word = self.fragment().to_owned();
            if word.is_empty() {
                return;
            }
            let before = self.previous(word.len());
            match best {
                Some(b) if b != word && self.layout() == Layout::English => {
                    self.erase(word.len(), out);
                    self.write(&b, out);
                    self.learn(before.clone(), &b, false, out);
                    self.st.undo = Some(Undo {
                        keys: word,
                        put: b.clone(),
                        word: b,
                        before,
                    });
                }
                _ => {
                    self.learn(before.clone(), &word, false, out);
                    if !ready && self.layout() == Layout::English {
                        self.st.late = Some(Undo {
                            keys: word.clone(),
                            put: word.clone(),
                            word,
                            before,
                        });
                    }
                }
            }
            return;
        }
        let before = self.previous(0);
        let keys = std::mem::take(&mut self.st.keys);
        let exact = std::mem::take(&mut self.st.composing);
        let put = best.unwrap_or_else(|| exact.clone());
        self.write(&put, out);
        self.learn(before.clone(), &put, false, out);
        let undo = Undo {
            keys,
            put: put.clone(),
            word: put.clone(),
            before,
        };
        if !ready {
            self.st.late = Some(undo);
        } else if put != exact {
            self.st.undo = Some(undo);
        }
    }

    fn pick(&mut self, i: usize, out: &mut Output) {
        let Some(word) = self.candidates().get(i).cloned() else {
            return;
        };
        if self.helps() {
            let old = self.fragment().len();
            let before = self.previous(old);
            self.clear();
            self.erase(old, out);
            self.learn(before, &word, true, out);
        }
        self.clear();
        self.write(&word, out);
        if self.st.after != Some(' ') {
            self.write(" ", out);
            self.st.own_space = self.helps();
        }
    }

    /// Backspace right after a correction brings back what was typed.
    fn take_back(&mut self, u: Undo, out: &mut Output) {
        if !self.st.before.ends_with(&u.put) {
            return self.backspace(false, out);
        }
        self.erase(u.put.len(), out);
        self.learnt(Job::Unlearn(u.before, u.word), out);
        self.st.held.clone_from(&u.keys);
        if self.layout() == Layout::Phonetic {
            self.st.keys = u.keys;
            self.compose();
        } else {
            self.write(&u.keys, out);
        }
    }

    /// After a picked word, a full stop goes before the space, not after it.
    fn close_up(&mut self, c: char, out: &mut Output) {
        let mark = matches!(c, '.' | ',' | '?' | '!' | ';' | ':' | '।' | ')');
        if mark && self.st.before.ends_with(' ') {
            self.erase(1, out);
        }
    }

    fn learn(&mut self, before: Option<String>, word: &str, sure: bool, out: &mut Output) {
        let word = word.trim_matches(|c| !is_letter(c) || c == '\'');
        if !word.is_empty() && word.chars().all(is_letter) {
            self.learnt(Job::Learn(before, word.to_owned(), sure), out);
        }
    }

    fn learnt(&self, job: Job, out: &mut Output) {
        // What is looked for or opened in an address field is nobody's vocabulary.
        if self.st.assist.learn && self.helps() && self.st.field == Field::Text {
            out.jobs.push(job);
        }
    }

    /// Deletes `n` bytes of finished text.
    fn erase(&mut self, n: usize, out: &mut Output) {
        // Only what was there before this event has to be deleted by the phone.
        let at = self.st.before.len() - n;
        out.delete += self.st.before[at..].encode_utf16().count() as u32;
        self.st.before.truncate(at);
    }

    // ---- Keys ----

    fn key(&mut self, c: char, out: &mut Output) {
        if c == ' ' {
            return self.space(false, out);
        }
        match self.layout() {
            Layout::Phonetic => {
                if self.st.keys.len() >= MAX_KEYS {
                    self.flush(out);
                }
                self.st.keys.push(c);
                self.compose();
            }
            layout => {
                let c = self.label(layout, c);
                // ১৫।৫ was meant as a decimal: ১৫.৫
                if layout == Layout::Probhat && is_digit(c) {
                    let mut b = self.st.before.chars().rev();
                    if b.next() == Some('।') && b.next().is_some_and(is_digit) {
                        self.st.before.pop();
                        out.delete = 1;
                        return self.write(&format!(".{c}"), out);
                    }
                }
                if !is_letter(c) {
                    self.settle(out);
                }
                self.write(c.encode_utf8(&mut [0; 4]), out);
            }
        }
    }

    fn space(&mut self, space_before: bool, out: &mut Output) {
        self.settle(out);
        if space_before && self.layout() == Layout::English && self.st.field == Field::Text {
            let mut b = self.st.before.chars().rev();
            if b.next() == Some(' ') && b.next().is_some_and(char::is_alphanumeric) {
                self.st.before.pop();
                out.delete = 1;
                return self.write(". ", out);
            }
        }
        self.write(" ", out);
        self.st.typed_space = true;
        for u in [&mut self.st.undo, &mut self.st.late].into_iter().flatten() {
            u.put.push(' ');
        }
    }

    fn backspace(&mut self, selection: bool, out: &mut Output) {
        if selection {
            out.finish = !self.st.composing.is_empty();
            self.clear();
            out.replace_selection = true;
            return;
        }
        let keys = self.st.keys.clone();
        if self.st.keys.pop().is_some() {
            self.erased = Some((keys, String::new()));
            return self.compose();
        }
        let whole = self.st.before.clone();
        let old = whole.encode_utf16().count();
        let b = &mut self.st.before;
        let Some(last) = b.chars().next_back() else {
            out.delete_key = true;
            return;
        };
        if is_bangla(last) || last.is_ascii() || JOINERS.contains(&last) {
            // One visible code point, and any invisible joiner on either side.
            strip_joiners(b);
            b.pop();
            strip_joiners(b);
        } else if let Some((i, _)) = b.grapheme_indices(true).next_back() {
            b.truncate(i);
        }
        out.delete = (old - b.encode_utf16().count()) as u32;
        let gone = whole[b.len()..].to_owned();
        self.erased = Some((String::new(), gone));
    }

    /// Spoken words, in place of the ones heard before.
    fn hear(&mut self, text: &str, done: bool, out: &mut Output) {
        if !self.st.heard {
            self.settle(out);
        }
        let text = text.trim();
        self.st.composing.clear();
        self.st.heard = !done && !text.is_empty();
        if text.is_empty() {
            return;
        }
        let mut said = String::new();
        let last = self.st.before.chars().next_back();
        if last.is_some_and(|c| !c.is_whitespace() && !matches!(c, '(' | '[' | '{' | '"' | '\'')) {
            said.push(' ');
        }
        let capital = self.wants_capital();
        let names = self.st.capitals == Capitals::Words;
        let codes = self.st.capitals == Capitals::Letters;
        let mut space = false;
        for (i, c) in text.chars().enumerate() {
            let big = i == 0 && capital || space && names || codes;
            space = c.is_whitespace();
            match self.layout() {
                Layout::English if big => said.extend(c.to_uppercase()),
                Layout::English => said.push(c),
                _ => said.push(self.digit(Layout::Phonetic, c)),
            }
        }
        if !done {
            self.st.composing = said;
            return;
        }
        if self.st.after != Some(' ') {
            said.push(' ');
            self.st.own_space = true;
        }
        self.write(&said, out);
    }

    /// The conjuncts a held key offers.
    pub fn conjuncts(&self, layout: Layout, key: char) -> String {
        let letter = match layout {
            Layout::Phonetic if key.is_ascii_alphabetic() => self
                .avro
                .convert(key.encode_utf8(&mut [0; 4]))
                .chars()
                .next(),
            Layout::Probhat => probhat::map(key),
            _ => None,
        };
        let all: Vec<&str> = letter.map_or(Vec::new(), |c| conjunct::of(c).collect());
        all.join(" ")
    }

    /// How unlikely each key is to come next: 16 for every halving. None where that is not known,
    /// and in fields where nothing should be guessed.
    pub fn unlikely(&self, key: char) -> Option<u8> {
        if !self.has_words() || self.st.private || self.st.heard {
            return None;
        }
        let last = match self.layout() {
            Layout::Phonetic => self.st.keys.chars().next_back(),
            _ => self.st.before.chars().next_back(),
        };
        touch::unlikely(self.layout(), last, key)
    }

    fn compose(&mut self) {
        self.st.composing = self.convert(&self.st.keys);
    }

    fn convert(&self, keys: &str) -> String {
        let s = self.avro.convert(keys);
        match self.digits() {
            Digits::English => s.chars().map(probhat::english_digit).collect(),
            _ => s,
        }
    }

    fn clear(&mut self) {
        self.st.keys.clear();
        self.st.composing.clear();
    }

    /// If the field that starts is the one that ended, its layout stays. True if a word goes on in it too.
    fn go_on(&mut self) -> bool {
        let Some(l) = self.left.take() else {
            return false;
        };
        let tail = |s: &str| s.chars().rev().take(SAME).collect::<String>();
        let b = &self.st.before;
        // Empty fields are all alike.
        let same = !b.is_empty()
            && (l.field, l.private) == (self.st.field, self.st.private)
            && tail(&l.text) == tail(b);
        if !same {
            self.left = Some(l);
            return false;
        }
        self.st.here = l.here;
        let open = !l.keys.is_empty()
            && self.layout() == Layout::Phonetic
            && self.st.before.ends_with(&self.convert(&l.keys));
        if !open {
            return false;
        }
        self.st.keys = l.keys;
        self.st.held = l.held;
        self.compose();
        let word = self.st.composing.len();
        self.st.before.truncate(self.st.before.len() - word);
        true
    }

    /// Turns the composing word into finished text.
    fn flush(&mut self, out: &mut Output) {
        self.st.keys.clear();
        let word = std::mem::take(&mut self.st.composing);
        self.write(&word, out);
    }

    fn write(&mut self, s: &str, out: &mut Output) {
        out.commit.push_str(s);
        let mut b = std::mem::take(&mut self.st.before);
        b.push_str(s);
        self.remember(b);
    }

    fn remember(&mut self, mut before: String) {
        let extra = before.chars().count().saturating_sub(MAX_BEFORE);
        if extra > 0 {
            if let Some((i, _)) = before.char_indices().nth(extra) {
                before.drain(..i);
            }
        }
        self.st.before = before;
    }

    /// A field for numbers knows only 0 to 9, whatever the letters around them.
    fn digits(&self) -> Digits {
        match self.st.field {
            Field::Number => Digits::English,
            _ => self.st.digits,
        }
    }

    fn digit(&self, layout: Layout, c: char) -> char {
        let forced = matches!(self.st.field, Field::Email | Field::Url | Field::Password);
        match (self.digits(), layout) {
            (Digits::Bangla, Layout::English) if !forced => probhat::bangla_digit(c),
            (Digits::Auto | Digits::Bangla, Layout::Phonetic) => probhat::bangla_digit(c),
            (Digits::English, _) => probhat::english_digit(c),
            _ => c,
        }
    }
}

fn last_word(s: &str, part: impl Fn(char) -> bool) -> &str {
    &s[s.char_indices()
        .rev()
        .take_while(|&(_, c)| part(c))
        .last()
        .map_or(s.len(), |(i, _)| i)..]
}

fn is_bangla(c: char) -> bool {
    ('\u{0980}'..='\u{09ff}').contains(&c) || matches!(c, '।' | '॥')
}

fn is_consonant(c: char) -> bool {
    matches!(c, '\u{995}'..='\u{9b9}' | '\u{9dc}'..='\u{9df}')
}

fn is_digit(c: char) -> bool {
    c.is_ascii_digit() || ('০'..='৯').contains(&c)
}

fn strip_joiners(s: &mut String) {
    while s.ends_with(JOINERS) {
        s.pop();
    }
}
