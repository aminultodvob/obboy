//! Finds the words a person may have meant: a best-first walk through the word tree,
//! paying for every difference between the word and what was typed.

use std::cmp::Reverse;
use std::collections::{BinaryHeap, HashMap, HashSet};
use std::hash::{BuildHasherDefault, Hasher};

use crate::dict::{character, letter, Dict, Node};
use crate::spell::{self, Context};
use crate::user::User;

/// What the typed letters are.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Script {
    /// English letters that stand for Bangla.
    Latin,
    /// Bangla letters, typed one by one.
    Bangla,
    English,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Found {
    pub word: String,
    pub score: i32,
    /// How far it is from what was typed.
    pub cost: i32,
    /// It says more than what was typed.
    pub longer: bool,
}

/// How many places a search may look at. Reached only by odd input.
const LIMIT: usize = 6000;
/// A word that is longer than what was typed must be this much more common.
const LONGER: i32 = 50;
const EACH: i32 = 4;
/// A slip of the finger.
const SLIP: i32 = 44;
const NEAR: i32 = 28;
/// A known word with an ending that the word file does not have together.
const ENDING: i32 = 80;
/// Only words at least this common take one.
const COMMON: i32 = 40;

const ENDINGS: &[&str] = &[
    "টা",
    "টি",
    "টার",
    "টির",
    "টাকে",
    "টিকে",
    "টাতে",
    "টিতে",
    "টাই",
    "টাও",
    "গুলো",
    "গুলোর",
    "গুলোকে",
    "গুলোতে",
    "গুলি",
    "গুলির",
    "কে",
    "কেও",
    "র",
    "রা",
    "এর",
    "ের",
    "েরা",
    "তে",
    "েতে",
    "দের",
    "েদের",
    "ে",
    "েই",
    "েও",
    "ও",
    "ই",
    "টুকু",
    "খানা",
    "জন",
];

const ENDING_TREE: u8 = 2;

#[derive(Clone, Copy)]
struct Place {
    /// 0 the word file, 1 the person's own words, 2 endings.
    tree: u8,
    letter: u8,
    at: u32,
    pos: u8,
    slips: u8,
    /// Letters past what was typed.
    past: u8,
    /// For endings: the weight of the word before.
    base: i16,
    cost: i32,
    context: Context,
    from: u32,
}

#[derive(Default)]
struct Quick(u64);
impl Hasher for Quick {
    fn finish(&self) -> u64 {
        self.0
    }
    fn write(&mut self, bytes: &[u8]) {
        for &x in bytes {
            self.write_u64(x as u64);
        }
    }
    fn write_u64(&mut self, x: u64) {
        self.0 = (self.0.rotate_left(5) ^ x).wrapping_mul(0x517c_c1b7_2722_0a95);
    }
}

pub struct Search<'a> {
    pub dict: Option<&'a Dict>,
    pub user: &'a User,
    pub endings: &'a Endings,
}

/// The endings as a little tree of their own.
pub struct Endings(crate::user::Tree);

impl Default for Endings {
    fn default() -> Self {
        let mut t = crate::user::Tree::default();
        for e in ENDINGS {
            t.set(e, 1);
        }
        Endings(t)
    }
}

impl Search<'_> {
    fn children(&self, tree: u8, at: u32) -> Vec<Node> {
        match (tree, self.dict) {
            (0, Some(d)) => d.children(at).collect(),
            (0, None) => Vec::new(),
            (1, _) => self.user.tree.children(at),
            _ => self.endings.0.children(at),
        }
    }

    /// The best words for `typed`, best first. `slips` is how many mistakes to allow.
    pub fn run(
        &self,
        script: Script,
        typed: &str,
        before: Option<&str>,
        slips: u8,
        want: usize,
    ) -> Vec<Found> {
        let keys: Vec<u8> = match script {
            Script::Bangla => typed.chars().filter_map(letter).collect(),
            Script::English => typed.to_ascii_lowercase().into_bytes(),
            Script::Latin => typed.as_bytes().to_vec(),
        };
        if keys.is_empty() || keys.len() > 40 {
            return Vec::new();
        }
        let mut places: Vec<Place> = Vec::with_capacity(1024);
        let mut heap = BinaryHeap::with_capacity(1024);
        let mut seen: HashSet<(u64, u64), BuildHasherDefault<Quick>> = HashSet::default();
        for (tree, best) in [
            (0, self.dict.map_or(0, |d| d.node(0).best)),
            (1, self.user.tree.node(0).best),
        ] {
            if best > 0 {
                heap.push((best as i32, Reverse(places.len() as u32)));
                places.push(Place {
                    tree,
                    letter: 0,
                    at: 0,
                    pos: 0,
                    slips: 0,
                    past: 0,
                    base: 0,
                    cost: 0,
                    context: Context::default(),
                    from: u32::MAX,
                });
            }
        }
        let mut found: HashMap<String, Found> = HashMap::new();
        let mut steps = Vec::new();
        let mut looked = 0;
        while let Some((_, Reverse(i))) = heap.pop() {
            looked += 1;
            if looked > LIMIT || found.len() >= want {
                break;
            }
            let p = places[i as usize];
            let mark =
                (p.at as u64) << 8 | (p.pos as u64) << 40 | (p.tree as u64) << 48 | p.slips as u64;
            let c = p.context;
            let more = c.last as u64
                | (c.open as u64) << 8
                | (c.joined as u64) << 9
                | (c.doubled as u64) << 10
                | (c.phola as u64) << 11
                | (p.past as u64) << 16
                | (p.base as u16 as u64) << 24;
            if !seen.insert((mark, more)) {
                continue;
            }
            let rest = &keys[p.pos as usize..];
            let here = self.node(p.tree, p.at);
            // Does a word end here?
            if here.own > 0 && p.at > 0 {
                let end = match script {
                    _ if p.past > 0 => Some(0),
                    Script::Latin => spell::finish(p.context, rest),
                    _ => rest.is_empty().then_some(0),
                };
                if let Some(end) = end {
                    let own = if p.tree == ENDING_TREE {
                        p.base as i32
                    } else {
                        here.own as i32
                    };
                    let cost = p.cost + end;
                    let word = self.spell_out(&places, i);
                    let new = Found {
                        score: own - cost,
                        cost,
                        longer: p.past > 0,
                        word,
                    };
                    match found.get_mut(&new.word) {
                        Some(old) if old.score >= new.score => {}
                        Some(old) => *old = new,
                        None => {
                            found.insert(new.word.clone(), new);
                        }
                    }
                }
                // Known words take endings.
                if script != Script::English
                    && p.tree != ENDING_TREE
                    && !rest.is_empty()
                    && here.own as i32 > COMMON
                    && p.past == 0
                {
                    heap.push((
                        (here.own as i32 - ENDING) - p.cost,
                        Reverse(places.len() as u32),
                    ));
                    places.push(Place {
                        tree: ENDING_TREE,
                        at: 0,
                        base: (here.own as i32 - ENDING) as i16,
                        from: i,
                        letter: 0,
                        ..p
                    });
                }
            }
            let bound = |k: &Node| {
                if p.tree == ENDING_TREE {
                    p.base as i32
                } else {
                    k.best as i32
                }
            };
            for k in self.children(p.tree, p.at) {
                if p.tree == ENDING_TREE && p.at == 0 && !fits(p.context, k.letter) {
                    continue;
                }
                let mut push =
                    |pos: usize, cost: i32, slips: u8, past: u8, context: Context, from: u32| {
                        heap.push((bound(&k) - cost, Reverse(places.len() as u32)));
                        places.push(Place {
                            tree: p.tree,
                            letter: k.letter,
                            at: k.at,
                            pos: pos as u8,
                            slips,
                            past,
                            base: p.base,
                            cost,
                            context,
                            from,
                        });
                    };
                let pos = p.pos as usize;
                if rest.is_empty() {
                    if p.tree != ENDING_TREE && p.past < 12 {
                        let cost = if p.past == 0 { LONGER } else { EACH };
                        push(pos, p.cost + cost, p.slips, p.past + 1, p.context, i);
                    }
                    if p.slips < slips && p.past == 0 {
                        push(pos, p.cost + SLIP, p.slips + 1, 0, p.context, i);
                    }
                    continue;
                }
                if script == Script::Latin {
                    steps.clear();
                    spell::step(p.context, k.letter, rest, &mut steps);
                    for s in &steps {
                        push(
                            pos + s.used,
                            p.cost + s.cost * spell::WEIGHT / 2,
                            p.slips,
                            0,
                            s.context,
                            i,
                        );
                    }
                    if p.slips < slips && pos > 0 {
                        // One key hit instead of another, or one too many.
                        steps.clear();
                        spell::step(p.context, k.letter, &rest[1..], &mut steps);
                        for s in &steps {
                            push(
                                pos + 1 + s.used,
                                p.cost + s.cost * spell::WEIGHT / 2 + SLIP,
                                p.slips + 1,
                                0,
                                s.context,
                                i,
                            );
                        }
                    }
                } else {
                    let context = Context {
                        last: k.letter,
                        ..Context::default()
                    };
                    let cost = same(script, k.letter, rest[0]);
                    if let Some(cost) = cost {
                        push(pos + 1, p.cost + cost, p.slips, 0, context, i);
                    }
                    if k.letter == b'\'' {
                        push(pos, p.cost + 6, p.slips, 0, context, i);
                    }
                    if p.slips < slips && cost != Some(0) {
                        // The first letter is seldom wrong.
                        let first = if pos == 0 { 20 } else { 0 };
                        let near = if script == Script::English && close(k.letter, rest[0]) {
                            NEAR
                        } else {
                            SLIP
                        };
                        push(pos + 1, p.cost + near + first, p.slips + 1, 0, context, i);
                        // One letter left out.
                        let double = k.letter == p.letter;
                        push(
                            pos,
                            p.cost + if double { NEAR - 8 } else { NEAR + 6 } + first,
                            p.slips + 1,
                            0,
                            context,
                            i,
                        );
                        // Two letters the wrong way round.
                        if rest.len() > 1 && rest[1] == k.letter {
                            if let Some(n) = self
                                .children(p.tree, k.at)
                                .into_iter()
                                .find(|n| n.letter == rest[0])
                            {
                                let from = places.len() as u32;
                                places.push(Place {
                                    letter: k.letter,
                                    from: i,
                                    ..p
                                });
                                let cost = p.cost + NEAR + first;
                                heap.push((bound(&n) - cost, Reverse(places.len() as u32)));
                                places.push(Place {
                                    letter: n.letter,
                                    at: n.at,
                                    pos: p.pos + 2,
                                    slips: p.slips + 1,
                                    cost,
                                    context,
                                    from,
                                    ..p
                                });
                            }
                        }
                    }
                }
            }
            // One key too many.
            if script != Script::Latin && p.slips < slips && !rest.is_empty() && p.at > 0 {
                let cost = p.cost
                    + if rest[0] == p.letter {
                        NEAR - 8
                    } else {
                        SLIP - 4
                    };
                heap.push((here.best as i32 - cost, Reverse(places.len() as u32)));
                places.push(Place {
                    pos: p.pos + 1,
                    slips: p.slips + 1,
                    cost,
                    from: i,
                    letter: 0,
                    ..p
                });
            }
        }
        let mut all: Vec<Found> = found.into_values().collect();
        if let Some(b) = before {
            let after = self.after(b);
            for f in &mut all {
                if let Some(w) = after.get(&f.word) {
                    f.score = f
                        .score
                        .max(w - f.cost - if f.longer { LONGER / 2 } else { 0 });
                }
            }
        }
        sort(&mut all);
        all
    }

    fn node(&self, tree: u8, at: u32) -> Node {
        match (tree, self.dict) {
            (0, Some(d)) => d.node(at),
            (1, _) => self.user.tree.node(at),
            _ => self.endings.0.node(at),
        }
    }

    fn spell_out(&self, places: &[Place], mut i: u32) -> String {
        let mut w = Vec::new();
        while let Some(p) = places.get(i as usize) {
            if p.letter > 0 {
                w.push(character(p.letter));
            }
            i = p.from;
        }
        w.iter().rev().collect()
    }

    /// How likely each word is after `before`, on the scale of single words.
    pub fn after(&self, before: &str) -> HashMap<String, i32> {
        let mut all = HashMap::new();
        if let Some((d, n)) = self.dict.and_then(|d| Some((d, d.find(before)?))) {
            for (at, pair) in d.after(n.at) {
                // The chance of it here, as if every word of the language followed this one.
                all.insert(d.word(at), pair as i32 - n.own as i32 + d.total - 24);
            }
        }
        for (w, n) in self.user.after(before) {
            let own = self.weight(&w);
            let mine = own + crate::user::points(n) * 2;
            let e = all.entry(w).or_insert(0);
            *e = (*e).max(mine);
        }
        all
    }

    pub fn weight(&self, word: &str) -> i32 {
        let shipped = self.dict.and_then(|d| d.find(word)).map_or(0, |n| n.own);
        shipped.max(self.user.tree.find(word).map_or(0, |n| n.own)) as i32
    }
}

pub fn sort(all: &mut [Found]) {
    all.sort_by(|a, b| {
        a.longer
            .cmp(&b.longer)
            .then(b.score.cmp(&a.score))
            .then_with(|| a.word.cmp(&b.word))
    });
}

/// Whether an ending that starts with `first` can follow this word.
fn fits(c: Context, first: u8) -> bool {
    let after_consonant = (0x95..=0xb9).contains(&c.last) || (0xdc..=0xdf).contains(&c.last);
    match character(first) {
        // "র" follows a vowel, "ের" a consonant.
        'এ' | 'র' => !after_consonant,
        '\u{09c7}' => after_consonant,
        _ => true,
    }
}

/// The cost of reading `typed` as `letter`, if they are the same letter or often confused.
fn same(script: Script, letter: u8, typed: u8) -> Option<i32> {
    if letter == typed {
        return Some(0);
    }
    if script != Script::Bangla {
        return None;
    }
    let (l, t) = (character(letter), character(typed));
    const ALIKE: &[&str] = &[
        "িী",
        "ুূ",
        "নণ",
        "শষস",
        "র\u{09dc}\u{09dd}",
        "যজ",
        "তৎ",
        "ইঈ",
        "উঊ",
        "ঙং",
        "টঠ",
        "ডঢ",
        "দধ",
        "বভ",
        "কখ",
        "গঘ",
        "চছ",
        "থত",
        "পফ",
    ];
    ALIKE
        .iter()
        .position(|s| s.contains(l) && s.contains(t))
        .map(|i| if i < 10 { 16 } else { 30 })
}

/// Next to each other on the keyboard.
fn close(a: u8, b: u8) -> bool {
    const ROWS: [&[u8]; 3] = [b"qwertyuiop", b"asdfghjkl", b"zxcvbnm"];
    let find = |k: u8| {
        ROWS.iter().enumerate().find_map(|(y, r)| {
            Some((
                r.iter().position(|&x| x == k)? as i32 * 2 + y as i32,
                y as i32,
            ))
        })
    };
    match (find(a), find(b)) {
        (Some((x, y)), Some((u, v))) => (x - u).abs() <= 2 && (y - v).abs() <= 1,
        _ => false,
    }
}
