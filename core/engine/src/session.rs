use unicode_segmentation::UnicodeSegmentation;

use crate::{avro::Avro, probhat};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Layout {
    Phonetic = 0,
    Probhat = 1,
    English = 2,
    /// Number, phone and date fields. Never chosen by the user.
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
    },
    Field {
        field: Field,
        /// Incognito: no suggestions, no learning.
        private: bool,
        before: String,
    },
    Layout(Layout),
    Digits(Digits),
    /// A tap on the suggestion strip.
    Pick(u32),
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
    /// The layout to show now. A field can force one.
    pub layout: Layout,
}

/// Longest word kept as composing text. Nobody types this; a stuck key might.
const MAX_KEYS: usize = 96;
/// How much finished text the core remembers, in characters.
const MAX_BEFORE: usize = 64;

const JOINERS: [char; 2] = ['\u{200c}', '\u{200d}'];

pub struct Session {
    avro: Avro,
    st: State,
}

#[derive(Debug, PartialEq)]
struct State {
    /// The layout the user chose, kept while a field forces another.
    chosen: Layout,
    field: Field,
    private: bool,
    digits: Digits,
    /// Latin keys of the word being composed.
    keys: String,
    composing: String,
    /// Finished text just left of the cursor, as far as we know it.
    before: String,
    /// The last event was a space the user typed.
    typed_space: bool,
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
            st: State {
                chosen: Layout::Phonetic,
                field: Field::Text,
                private: false,
                digits: Digits::Auto,
                keys: String::new(),
                composing: String::new(),
                before: String::new(),
                typed_space: false,
            },
        }
    }

    pub fn composing(&self) -> &str {
        &self.st.composing
    }

    /// The layout in force: a field may override the user's choice.
    pub fn layout(&self) -> Layout {
        match self.st.field {
            Field::Text => self.st.chosen,
            Field::Number => Layout::Number,
            Field::Email | Field::Url | Field::Password => Layout::English,
        }
    }

    pub fn wants_capital(&self) -> bool {
        self.layout() == Layout::English && self.st.field == Field::Text && {
            let b = &self.st.before;
            let t = b.trim_end_matches(' ');
            t.is_empty()
                || t.ends_with('\n')
                || (t.len() < b.len() && t.ends_with(['.', '!', '?', '।']))
        }
    }

    /// The strict result, then the keys as typed.
    pub fn candidates(&self) -> Vec<String> {
        let st = &self.st;
        if st.keys.is_empty() {
            return Vec::new();
        }
        let mut c = vec![st.composing.clone()];
        if st.keys != st.composing {
            c.push(st.keys.clone());
        }
        c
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
            layout: Layout::Phonetic,
        };
        let space_before = std::mem::take(&mut self.st.typed_space);
        match event {
            Event::Key(c) => self.key(c, &mut out),
            Event::Text(t) => {
                self.flush(&mut out);
                self.write(&t, &mut out);
            }
            Event::Space => self.space(space_before, &mut out),
            Event::Enter { newline } => {
                self.flush(&mut out);
                if newline {
                    self.write("\n", &mut out);
                }
            }
            Event::Backspace { selection } => self.backspace(selection, &mut out),
            Event::CursorMoved { before } => {
                out.finish = !self.st.composing.is_empty();
                self.clear();
                self.remember(before);
            }
            Event::Field {
                field,
                private,
                before,
            } => {
                // The old field already owns whatever was composing in it.
                self.clear();
                self.st.field = field;
                self.st.private = private || field == Field::Password;
                self.remember(before);
            }
            Event::Layout(l) => {
                self.flush(&mut out);
                if self.st.field == Field::Text && l != Layout::Number {
                    self.st.chosen = l;
                }
            }
            Event::Digits(d) => {
                self.flush(&mut out);
                self.st.digits = d;
            }
            Event::Pick(i) => {
                if let Some(word) = self.candidates().get(i as usize) {
                    self.clear();
                    self.write(&format!("{word} "), &mut out);
                }
            }
        }
        out.composing.clone_from(&self.st.composing);
        out.candidates = self.candidates();
        out.layout = self.layout();
        out
    }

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
                self.write(c.encode_utf8(&mut [0; 4]), out);
            }
        }
    }

    fn space(&mut self, space_before: bool, out: &mut Output) {
        self.flush(out);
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
    }

    fn backspace(&mut self, selection: bool, out: &mut Output) {
        if selection {
            out.finish = !self.st.composing.is_empty();
            self.clear();
            out.replace_selection = true;
            return;
        }
        if self.st.keys.pop().is_some() {
            return self.compose();
        }
        let old = self.st.before.encode_utf16().count();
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
    }

    fn compose(&mut self) {
        let s = self.avro.convert(&self.st.keys);
        self.st.composing = match self.st.digits {
            Digits::English => s.chars().map(probhat::english_digit).collect(),
            _ => s,
        };
    }

    fn clear(&mut self) {
        self.st.keys.clear();
        self.st.composing.clear();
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

    fn digit(&self, layout: Layout, c: char) -> char {
        let forced = matches!(self.st.field, Field::Email | Field::Url | Field::Password);
        match (self.st.digits, layout) {
            (Digits::Bangla, Layout::English) if !forced => probhat::bangla_digit(c),
            (Digits::Auto | Digits::Bangla, Layout::Phonetic) => probhat::bangla_digit(c),
            (Digits::English, _) => probhat::english_digit(c),
            _ => c,
        }
    }
}

fn is_bangla(c: char) -> bool {
    ('\u{0980}'..='\u{09ff}').contains(&c) || matches!(c, '।' | '॥')
}

fn is_digit(c: char) -> bool {
    c.is_ascii_digit() || ('০'..='৯').contains(&c)
}

fn strip_joiners(s: &mut String) {
    while s.ends_with(JOINERS) {
        s.pop();
    }
}
