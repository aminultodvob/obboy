//! The slow half: word files and the person's own words. It runs on another thread,
//! takes [`Job`]s from the session and gives [`Reply`]s back.

use crate::dict::{Dict, Node};
use crate::suggest::{Endings, Found, Script, Search};
use crate::user::User;

/// A word this near is another spelling of the same one: ন for ণ, ি for ী.
const SAME: i32 = 10;
/// Words up to this weight are so rare that spelling one exactly says little.
const RARE: i32 = 50;
/// The most another word must be ahead. This and [`RARE`] were chosen on Dakshina's dev list.
const LEAD: i32 = 45;
/// Words to offer besides the exact ones.
const WORDS: usize = 3;
const SHOWN: usize = 5;

/// One word to find. Holds typed text, so it never prints itself.
#[derive(Clone, PartialEq, Eq)]
pub struct Ask {
    pub script: Script,
    /// The letters as typed.
    pub keys: String,
    /// What the strict rules make of them.
    pub exact: String,
    pub before: Option<String>,
    /// Punctuation typed together with the word.
    pub head: String,
    pub tail: String,
    /// The best word may go first. If not, the exact one does.
    pub smart: bool,
}

#[derive(Clone, PartialEq, Eq)]
pub enum Job {
    Suggest(u32, Ask),
    /// The word before, the word, and whether it was picked by hand.
    Learn(Option<String>, String, bool),
    Unlearn(Option<String>, String),
}

impl std::fmt::Debug for Job {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(match self {
            Job::Suggest(..) => "Suggest",
            Job::Learn(..) => "Learn",
            Job::Unlearn(..) => "Unlearn",
        })
    }
}

#[derive(Clone, PartialEq, Eq, Default)]
pub struct Reply {
    pub serial: u32,
    /// The first is what Space should take.
    pub offers: Vec<String>,
    pub next: bool,
}

impl std::fmt::Debug for Reply {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "Reply({})", self.serial)
    }
}

/// Part of a word, for every layout.
pub fn is_letter(c: char) -> bool {
    c.is_ascii_alphabetic()
        || c == '\''
        || matches!(c, '\u{0981}'..='\u{0983}' | '\u{0985}'..='\u{09e3}' | '\u{200d}' | '\u{200c}')
}

#[derive(Default)]
pub struct Engine {
    pub bangla: Option<Dict>,
    pub english: Option<Dict>,
    pub user: User,
    pub endings: Endings,
}

impl Engine {
    pub fn work(&mut self, job: Job) -> Option<Reply> {
        match job {
            Job::Suggest(serial, ask) => {
                let (offers, next) = self.suggest(&ask);
                return Some(Reply {
                    serial,
                    offers,
                    next,
                });
            }
            Job::Learn(before, word, sure) => {
                let word = self.plain(&word);
                let shipped = self.shipped(&word).map_or(0, |n| n.own);
                self.user.learn(before.as_deref(), &word, shipped, sure);
            }
            Job::Unlearn(before, word) => {
                let word = self.plain(&word);
                self.user.unlearn(before.as_deref(), &word);
            }
        }
        None
    }

    /// English is looked up in small letters, and Bangla without the joiner nobody sees.
    fn plain(&self, word: &str) -> String {
        word.to_ascii_lowercase().replace('\u{200c}', "")
    }

    fn dict(&self, english: bool) -> Option<&Dict> {
        if english { &self.english } else { &self.bangla }.as_ref()
    }

    fn shipped(&self, word: &str) -> Option<Node> {
        self.dict(word.is_ascii())?.find(word)
    }

    fn suggest(&self, a: &Ask) -> (Vec<String>, bool) {
        let search = Search {
            dict: self.dict(a.script == Script::English),
            user: &self.user,
            endings: &self.endings,
        };
        let before = a.before.as_deref().map(|b| self.plain(b));
        let before = before.as_deref();
        if a.keys.is_empty() {
            let mut next: Vec<(String, i32)> =
                search.after(before.unwrap_or("")).into_iter().collect();
            next.retain(|(w, _)| !self.rude(w) && w.is_ascii() == (a.script == Script::English));
            next.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
            let words = next
                .into_iter()
                .take(WORDS)
                .map(|(w, _)| self.shape(w, ""))
                .collect();
            return (words, true);
        }
        let size = a.keys.chars().count();
        let slips = match a.script {
            Script::Latin => 0,
            Script::Bangla => (size > 3) as u8,
            Script::English => (size > 2) as u8 + (size > 5) as u8,
        };
        let mut found = search.run(a.script, &a.keys, before, slips, 24);
        if a.script == Script::Latin && size > 4 && found.iter().all(|f| f.longer || f.cost > 90) {
            found = search.run(a.script, &a.keys, before, 1, 24);
        }
        found.retain(|f| f.cost <= 10 && !f.longer || !self.rude(&f.word));
        let mut all = match a.script {
            Script::Latin => self.bangla_words(a, &found, size),
            Script::Bangla => vec![a.exact.clone()],
            Script::English => self.english_words(a, &found, size),
        };
        // Past the first, a longer word may well be the better guess.
        found.sort_by(|a, b| b.score.cmp(&a.score).then_with(|| a.word.cmp(&b.word)));
        for f in found.iter().filter(|f| f.score > -40) {
            let w = self.shape(
                f.word.clone(),
                if a.script == Script::English {
                    &a.keys
                } else {
                    ""
                },
            );
            if all.len() < WORDS && !all.contains(&w) {
                all.push(w);
            }
        }
        for w in [&a.exact, &a.keys] {
            if !all.contains(w) && all.len() < SHOWN {
                all.push(w.clone());
            }
        }
        (
            all.into_iter()
                .map(|w| format!("{}{w}{}", a.head, a.tail))
                .collect(),
            false,
        )
    }

    /// The word Space takes when Bangla is typed with English letters.
    fn bangla_words(&self, a: &Ask, found: &[Found], size: usize) -> Vec<String> {
        let exact = self.plain(&a.exact);
        // Someone who types capitals knows the rules: only a word that fits them just as well may
        // take the place of what they spell.
        let careful = a
            .keys
            .contains(|c: char| c.is_ascii_uppercase() || c == '`');
        let known = self.shipped(&exact).is_some() || self.user.tree.find(&exact).is_some();
        let far = if careful && known {
            -1
        } else if careful {
            10
        } else {
            30 + 18 * size as i32
        };
        match found.first() {
            Some(f)
                if a.smart
                    && !f.longer
                    && f.cost <= far
                    && (f.cost <= SAME || f.score >= self.keep(&exact, found)) =>
            {
                vec![f.word.clone()]
            }
            _ => vec![a.exact.clone()],
        }
    }

    /// The score another word needs to take the place of a real one that was spelt by the rules.
    /// The more common that one is, the surer it is that it was meant.
    fn keep(&self, exact: &str, found: &[Found]) -> i32 {
        let Some(f) = found.iter().find(|f| f.word == exact && !f.longer) else {
            return i32::MIN;
        };
        let known = self.shipped(exact).map_or(0, |n| n.own as i32);
        f.score + (known - RARE).clamp(0, LEAD)
    }

    fn english_words(&self, a: &Ask, found: &[Found], size: usize) -> Vec<String> {
        let typed = vec![a.exact.clone()];
        let word = self.plain(&a.keys);
        if !a.smart {
            return typed;
        }
        if self.shipped(&word).is_some() || self.user.tree.find(&word).is_some() {
            // Known. At most it wants its capital: i, monday.
            return vec![self.shape(word, &a.keys)];
        }
        let mut real = found.iter().filter(|f| !f.longer);
        match (real.next(), real.next()) {
            (Some(f), second) if self.sure(f, second, size) => {
                vec![self.shape(f.word.clone(), &a.keys)]
            }
            _ => typed,
        }
    }

    /// Only a clear case is corrected: one slip, a common word, and nothing else as likely.
    /// Many type Bangla with the English layout, so the shorter the word, the clearer it must be.
    fn sure(&self, f: &Found, second: Option<&Found>, size: usize) -> bool {
        let clear = second.is_none_or(|s| f.score >= s.score + 12);
        let (far, common) = match size {
            0..=2 => (6, 0),
            3 => (28, 150),
            4 | 5 => (34, 90),
            _ => (60, 90),
        };
        f.cost <= 6 || (f.cost <= far && f.score + f.cost > common && clear)
    }

    fn rude(&self, word: &str) -> bool {
        self.shipped(word).is_some_and(|n| n.capitals & 4 != 0)
    }

    /// Gives an English word the capitals it always has, or the ones that were typed.
    fn shape(&self, word: String, typed: &str) -> String {
        if !word.is_ascii() {
            return word;
        }
        let mut letters = typed.chars().filter(char::is_ascii_alphabetic);
        let first = letters.next().is_some_and(|c| c.is_ascii_uppercase());
        let mut rest = letters.peekable();
        let shouted = first && rest.peek().is_some() && rest.all(|c| c.is_ascii_uppercase());
        let capitals = self.shipped(&word).map_or(0, |n| n.capitals);
        if shouted || capitals & 2 != 0 {
            word.to_ascii_uppercase()
        } else if first || capitals & 1 != 0 {
            word[..1].to_ascii_uppercase() + &word[1..]
        } else {
            word
        }
    }
}
