//! What this person types: their own words, how often, and what follows what.
//! It lives on the phone only. [`User::save`] gives the bytes, the app keeps the file.

use std::collections::HashMap;

use crate::dict::{letter, Node};

/// More words than anyone uses; the least used go first.
const WORDS: usize = 5000;
const PAIRS: usize = 10_000;
/// A word we do not know is offered once it was typed this often, so that a slip is not learnt.
const TRUST: u32 = 2;
/// What such a word weighs to begin with: like one seen some tens of times.
const NEW: i32 = 70;

/// Points for having been used `n` times.
pub fn points(n: u32) -> i32 {
    ((n.min(200) as f32 + 1.0).log2() * 12.0) as i32
}

#[derive(Default)]
struct Spot {
    letter: u8,
    best: u8,
    own: u8,
    kids: Vec<u32>,
}

/// The same tree as [`crate::dict::Dict`], but one that can grow.
pub struct Tree(Vec<Spot>);

impl Default for Tree {
    fn default() -> Self {
        Tree(vec![Spot::default()])
    }
}

impl Tree {
    pub fn node(&self, at: u32) -> Node {
        let s = &self.0[at as usize];
        Node {
            at,
            letter: s.letter,
            best: s.best,
            own: s.own,
            capitals: 0,
        }
    }

    pub fn children(&self, at: u32) -> Vec<Node> {
        self.0[at as usize]
            .kids
            .iter()
            .map(|&k| self.node(k))
            .collect()
    }

    pub fn find(&self, word: &str) -> Option<Node> {
        let mut n = self.node(0);
        for c in word.chars() {
            let l = letter(c)?;
            n = self.children(n.at).into_iter().find(|k| k.letter == l)?;
        }
        (n.own > 0).then_some(n)
    }

    pub fn set(&mut self, word: &str, weight: u8) {
        let Some(letters) = word.chars().map(letter).collect::<Option<Vec<u8>>>() else {
            return;
        };
        let mut at = 0;
        self.0[0].best = self.0[0].best.max(weight);
        for l in letters {
            let kid = self.0[at]
                .kids
                .iter()
                .copied()
                .find(|&k| self.0[k as usize].letter == l);
            at = kid.unwrap_or_else(|| {
                self.0.push(Spot {
                    letter: l,
                    ..Spot::default()
                });
                let k = self.0.len() as u32 - 1;
                self.0[at].kids.push(k);
                k
            }) as usize;
            self.0[at].best = self.0[at].best.max(weight);
        }
        self.0[at].own = weight;
    }

    pub fn words(&self) -> usize {
        self.0.iter().filter(|s| s.own > 0).count()
    }
}

#[derive(Default)]
pub struct User {
    words: HashMap<String, Used>,
    pairs: HashMap<String, HashMap<String, u32>>,
    pub tree: Tree,
    clock: u32,
    changed: bool,
}

#[derive(Clone, Copy, Default)]
struct Used {
    times: u32,
    last: u32,
    /// Its weight in the word file, 0 if it is not there.
    shipped: u8,
}

impl User {
    /// `word` was meant. `sure` if it was picked by hand.
    pub fn learn(&mut self, before: Option<&str>, word: &str, shipped: u8, sure: bool) {
        self.clock += 1;
        let u = self.words.entry(word.to_owned()).or_default();
        u.times += if sure { TRUST } else { 1 };
        u.last = self.clock;
        u.shipped = shipped;
        let u = *u;
        self.weigh(word, u);
        if let Some(b) = before {
            *self
                .pairs
                .entry(b.to_owned())
                .or_default()
                .entry(word.to_owned())
                .or_default() += 1;
        }
        self.changed = true;
        if self.words.len() > WORDS {
            self.prune();
        }
    }

    /// `word` was not meant after all.
    pub fn unlearn(&mut self, before: Option<&str>, word: &str) {
        let Some(u) = self.words.get_mut(word) else {
            return;
        };
        u.times = u.times.saturating_sub(1);
        let u = *u;
        if u.times == 0 {
            self.words.remove(word);
        }
        self.weigh(word, u);
        if let Some(n) = before
            .and_then(|b| self.pairs.get_mut(b))
            .and_then(|p| p.get_mut(word))
        {
            *n = n.saturating_sub(1);
        }
        self.changed = true;
    }

    fn weigh(&mut self, word: &str, u: Used) {
        let known = u.shipped > 0;
        let weight = if u.times == 0 || (!known && u.times < TRUST) {
            0
        } else {
            let from = if known { u.shipped as i32 } else { NEW };
            (from + points(u.times)).min(250) as u8
        };
        if weight > 0 || self.tree.find(word).is_some() {
            self.tree.set(word, weight);
        }
    }

    pub fn after(&self, before: &str) -> Vec<(String, u32)> {
        self.pairs
            .get(before)
            .into_iter()
            .flatten()
            .filter(|p| *p.1 > 0)
            .map(|(w, n)| (w.clone(), *n))
            .collect()
    }

    pub fn is_empty(&self) -> bool {
        self.words.is_empty()
    }

    fn prune(&mut self) {
        let mut all: Vec<(u32, u32, String)> = self
            .words
            .iter()
            .map(|(w, u)| (u.times.min(8) * 600 + u.last, u.last, w.clone()))
            .collect();
        all.sort();
        for (_, _, w) in all.into_iter().take(WORDS / 10) {
            self.words.remove(&w);
        }
        self.pairs.retain(|b, p| {
            self.words.contains_key(b) && {
                p.retain(|w, _| self.words.contains_key(w));
                !p.is_empty()
            }
        });
        while self.pairs.values().map(HashMap::len).sum::<usize>() > PAIRS {
            // Pairs seen once say the least.
            let least = self
                .pairs
                .values()
                .flat_map(|p| p.values())
                .min()
                .copied()
                .unwrap_or(0);
            self.pairs.retain(|_, p| {
                p.retain(|_, n| *n > least);
                !p.is_empty()
            });
        }
        self.rebuild();
    }

    fn rebuild(&mut self) {
        self.tree = Tree::default();
        for (w, u) in self.words.clone() {
            self.weigh(&w, u);
        }
    }

    /// The bytes to keep, or None if nothing changed since the last time.
    pub fn save(&mut self) -> Option<Vec<u8>> {
        if !std::mem::take(&mut self.changed) {
            return None;
        }
        let mut s = String::from("obboy 1\n");
        for (w, u) in &self.words {
            s.push_str(&format!("w\t{w}\t{}\t{}\t{}\n", u.times, u.last, u.shipped));
        }
        for (b, p) in &self.pairs {
            for (w, n) in p {
                s.push_str(&format!("p\t{b}\t{w}\t{n}\n"));
            }
        }
        Some(s.into_bytes())
    }

    /// Anything damaged is left out.
    pub fn load(bytes: &[u8]) -> User {
        let mut u = User::default();
        let text = String::from_utf8_lossy(bytes);
        if !text.starts_with("obboy 1\n") {
            return u;
        }
        for line in text.lines().skip(1) {
            let f: Vec<&str> = line.split('\t').collect();
            match f[..] {
                ["w", w, times, last, shipped] => {
                    if let (Ok(times), Ok(last), Ok(shipped)) =
                        (times.parse(), last.parse(), shipped.parse())
                    {
                        u.clock = u.clock.max(last);
                        u.words.insert(
                            w.to_owned(),
                            Used {
                                times,
                                last,
                                shipped,
                            },
                        );
                    }
                }
                ["p", b, w, n] => {
                    if let Ok(n) = n.parse() {
                        u.pairs
                            .entry(b.to_owned())
                            .or_default()
                            .insert(w.to_owned(), n);
                    }
                }
                _ => {}
            }
        }
        u.rebuild();
        u
    }
}
