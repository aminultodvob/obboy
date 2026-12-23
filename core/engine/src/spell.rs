//! How people write Bangla with English letters. Not a parser: for each Bangla letter it
//! lists every way it gets spelt, and what each way costs. [`crate::suggest`] walks the
//! word tree with it, so only real words are ever considered.
//!
//! Costs are written small and count [`WEIGHT`] / 2 times on the scale of the word file,
//! where 12 points make a word half as likely. The weight was chosen on Dakshina's dev list.
//! They describe habits of spelling. No word is ever named here.

pub const WEIGHT: i32 = 5;

/// What came before, as far as spelling cares.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Hash)]
pub struct Context {
    /// A consonant whose own vowel (অ) may still be spelt out.
    pub open: bool,
    /// The last letter was a hasanta.
    pub joined: bool,
    /// The last consonant was typed double, or with an `x`: a silent one may follow.
    pub doubled: bool,
    /// য-ফলা came last, which turns the vowel after it towards এ.
    pub phola: bool,
    /// The last letter other than a hasanta or a joiner, 0 at the start.
    pub last: u8,
}

pub struct Step {
    /// How many keys it used.
    pub used: usize,
    pub cost: i32,
    pub context: Context,
}

const fn b(c: char) -> u8 {
    (c as u32 - 0x900) as u8
}

const HASANTA: u8 = b('\u{09cd}');
const CANDRABINDU: u8 = b('\u{0981}');
const JOINER: u8 = 1;

/// আ and া, which an "i" may stand for if ই follows.
const LONG_I: [u8; 2] = [b('আ'), b('\u{09be}')];

type Ways = &'static [(&'static str, i32)];

/// The ways to spell a letter on its own, whatever is around it.
fn ways(letter: u8) -> Ways {
    match char::from_u32(letter as u32 + 0x900).unwrap_or(' ') {
        'অ' => &[("o", 0), ("a", 8), ("", 14)],
        'আ' => &[("a", 0), ("aa", 2), ("u", 24), ("i", 26)],
        'ই' => &[("i", 0), ("y", 8), ("e", 14), ("ee", 10)],
        'ঈ' => &[("I", 0), ("i", 3), ("ee", 4), ("e", 20)],
        'উ' => &[("u", 0), ("oo", 10), ("w", 14), ("o", 20)],
        'ঊ' => &[("U", 0), ("u", 3), ("oo", 8)],
        'ঋ' => &[("rri", 0), ("ri", 3), ("r", 20)],
        'এ' => &[("e", 0), ("a", 12), ("ae", 10), ("i", 24), ("A", 12)],
        'ঐ' => &[("OI", 0), ("oi", 2), ("oy", 6), ("ai", 14)],
        'ও' => &[("O", 0), ("o", 2), ("w", 6), ("u", 22)],
        'ঔ' => &[("OU", 0), ("ou", 2), ("ow", 6)],
        'া' => &[
            ("a", 0),
            ("aa", 2),
            ("u", 24),
            ("e", 26),
            ("o", 28),
            ("i", 26),
            ("y", 26),
        ],
        'ি' => &[("i", 0), ("e", 16), ("ee", 10), ("y", 14), ("ea", 14)],
        'ী' => &[("I", 0), ("i", 3), ("ee", 4), ("e", 20), ("y", 12)],
        'ু' => &[("u", 0), ("oo", 10), ("o", 18)],
        'ূ' => &[("U", 0), ("u", 3), ("oo", 8), ("o", 22)],
        'ৃ' => &[("rri", 0), ("ri", 3), ("ry", 10), ("re", 14), ("r", 16)],
        'ে' => &[
            ("e", 0),
            ("a", 18),
            ("ae", 12),
            ("i", 20),
            ("ay", 14),
            ("ey", 8),
            ("ai", 14),
        ],
        'ৈ' => &[("OI", 0), ("oi", 2), ("oy", 6), ("ai", 14), ("ei", 16)],
        'ো' => &[
            ("O", 0),
            ("o", 2),
            ("u", 20),
            ("oo", 12),
            ("ow", 10),
            ("oa", 10),
        ],
        'ৌ' => &[("OU", 0), ("ou", 2), ("ow", 6), ("au", 14)],
        'ক' => &[("k", 0), ("c", 18), ("q", 14), ("x", 4), ("ck", 8)],
        'খ' => &[("kh", 0), ("k", 24)],
        'গ' => &[("g", 0)],
        'ঘ' => &[("gh", 0), ("g", 22)],
        'ঙ' => &[("Ng", 0), ("ng", 0), ("n", 4)],
        'চ' => &[("c", 0), ("ch", 0)],
        'ছ' => &[("ch", 0), ("chh", 0), ("c", 12), ("s", 16), ("sh", 26)],
        'জ' => &[("j", 0), ("z", 8), ("g", 12)],
        'ঝ' => &[("jh", 0), ("zh", 6), ("j", 22)],
        'ঞ' => &[("NG", 0), ("n", 4), ("ng", 10)],
        'ট' => &[("T", 0), ("t", 4)],
        'ঠ' => &[("Th", 0), ("th", 4), ("t", 26)],
        'ড' => &[("D", 0), ("d", 4)],
        'ঢ' => &[("Dh", 0), ("dh", 4), ("d", 26)],
        'ণ' => &[("N", 0), ("n", 2)],
        'ত' => &[("t", 0), ("th", 24)],
        'থ' => &[("th", 0), ("t", 24)],
        'দ' => &[("d", 0), ("dh", 26)],
        'ধ' => &[("dh", 0), ("d", 22)],
        'ন' => &[("n", 0)],
        'প' => &[("p", 0)],
        'ফ' => &[("ph", 0), ("f", 0), ("p", 28)],
        'ব' => &[("b", 0), ("v", 18), ("w", 14)],
        'ভ' => &[("bh", 0), ("v", 0), ("b", 24)],
        'ম' => &[("m", 0)],
        'য' => &[("z", 0), ("j", 0), ("g", 28), ("y", 24)],
        'র' => &[("r", 0)],
        'ল' => &[("l", 0)],
        'শ' => &[("sh", 0), ("S", 0), ("s", 7), ("ch", 28), ("ti", 14)],
        'ষ' => &[("Sh", 0), ("sh", 4), ("s", 8)],
        'স' => &[("s", 0), ("sh", 6), ("c", 20), ("ch", 28)],
        'হ' => &[("h", 0), ("", 22)],
        '\u{09dc}' => &[("R", 0), ("r", 3), ("d", 20), ("rh", 12)],
        '\u{09dd}' => &[("Rh", 0), ("rh", 2), ("r", 6)],
        '\u{09df}' => &[
            ("y", 0),
            ("Y", 0),
            ("", 10),
            ("i", 10),
            ("e", 14),
            ("w", 20),
        ],
        'ৎ' => &[("t``", 0), ("t", 2), ("th", 22)],
        'ং' => &[("ng", 0), ("n", 14), ("m", 16), ("ngo", 14)],
        'ঃ' => &[(":", 0), ("h", 5), ("", 4)],
        _ => &[],
    }
}

/// A consonant under another one is often silent, or changes what the pair sounds like.
fn joined_ways(letter: u8, c: Context) -> Ways {
    let last = char::from_u32(c.last as u32 + 0x900).unwrap_or(' ');
    match (last, char::from_u32(letter as u32 + 0x900).unwrap_or(' ')) {
        ('অ' | 'এ', 'য') => &[("", 0), ("y", 0)],
        (_, 'য') if c.doubled => &[("", 0), ("y", 2)],
        (_, 'য') => &[("y", 0), ("", 12), ("i", 12), ("j", 14), ("z", 14)],
        ('ম', 'ব') => &[("b", 0), ("v", 18)],
        (_, 'ব') if c.doubled => &[("", 0), ("w", 2)],
        (_, 'ব') => &[("w", 0), ("", 8), ("b", 2), ("v", 14)],
        (_, 'ম') if c.doubled => &[("", 0), ("m", 0)],
        (_, 'ম') => &[("m", 0), ("", 18)],
        ('ক', 'ষ') if c.doubled => &[("", 0), ("sh", 4), ("h", 0), ("kh", 6)],
        ('ক', 'ষ') => &[
            ("Sh", 0),
            ("sh", 0),
            ("S", 0),
            ("kh", 0),
            ("h", 6),
            ("s", 8),
            ("", 24),
        ],
        ('ক', 'স') if c.doubled => &[("", 0), ("s", 6)],
        ('জ', 'ঞ') => &[("NG", 0), ("", 0), ("y", 2), ("n", 10)],
        ('ঙ', 'গ') => &[("g", 0), ("", 2)],
        ('চ', 'ছ') => &[
            ("ch", 0),
            ("chh", 0),
            ("hh", 0),
            ("h", 4),
            ("c", 14),
            ("", 16),
        ],
        ('দ', 'ধ') | ('ত', 'থ') | ('ট', 'ঠ') | ('ক', 'খ') | ('ব', 'ভ') | ('গ', 'ঘ') => {
            match letter {
                l if l == b('ধ') => &[("dh", 0), ("h", 10), ("d", 20)],
                l if l == b('থ') => &[("th", 0), ("h", 10)],
                l if l == b('ঠ') => &[("Th", 0), ("th", 2), ("h", 10)],
                l if l == b('খ') => &[("kh", 0), ("h", 10)],
                l if l == b('ভ') => &[("bh", 0), ("h", 10), ("v", 0)],
                _ => &[("gh", 0), ("h", 10)],
            }
        }
        _ => ways(letter),
    }
}

/// The plainest spelling of a word, for counting which key follows which.
pub fn usual(word: &[char]) -> String {
    let mut keys = String::new();
    let mut c = Context::default();
    let mut bare = false;
    for &x in word {
        let l = b(x);
        let consonant = is_consonant(l);
        if bare && consonant && !c.joined {
            keys.push('o');
        }
        if x == '\u{9cd}' {
            c.joined = true;
            continue;
        }
        if x == '\u{200d}' {
            continue;
        }
        let table = if c.joined { joined_ways(l, c) } else { ways(l) };
        // Few people type capitals.
        let small = |w: &&(&str, i32)| w.0.bytes().all(|k| !k.is_ascii_uppercase());
        if let Some((w, _)) = table.iter().filter(small).min_by_key(|w| w.1) {
            keys.push_str(w);
        }
        bare = consonant;
        c = Context {
            last: l,
            ..Context::default()
        };
    }
    keys
}

fn is_sign(l: u8) -> bool {
    (b('\u{09be}')..=b('\u{09cc}')).contains(&l)
}

fn is_consonant(l: u8) -> bool {
    (b('\u{0995}')..=b('\u{09b9}')).contains(&l) || (b('\u{09dc}')..=b('\u{09df}')).contains(&l)
}

/// What it costs to read the start of `keys` as `way`. A capital the rules did not ask
/// for was typed on purpose, so it is not simply ignored.
fn reads(keys: &[u8], way: &str) -> Option<i32> {
    let way = way.as_bytes();
    if keys.len() < way.len() {
        return None;
    }
    let mut cost = 0;
    for (k, w) in keys.iter().zip(way) {
        if k != w {
            if !w.is_ascii_lowercase() || k.to_ascii_lowercase() != *w {
                return None;
            }
            cost += 14;
        }
    }
    Some(cost)
}

/// Every way to read the start of `keys` as `letter`.
pub fn step(c: Context, letter: u8, keys: &[u8], out: &mut Vec<Step>) {
    if letter == JOINER {
        let context = c;
        return out.push(Step {
            used: 0,
            cost: 0,
            context,
        });
    }
    if letter == HASANTA {
        let context = Context {
            open: false,
            joined: true,
            phola: false,
            ..c
        };
        out.push(Step {
            used: 0,
            cost: 0,
            context,
        });
        if keys.starts_with(b",,") {
            out.push(Step {
                used: 2,
                cost: 0,
                context,
            });
        }
        // A vowel that is said but not written: "porodhan" for প্রধান.
        if keys.first() == Some(&b'o') {
            out.push(Step {
                used: 1,
                cost: 26,
                context,
            });
        }
        return;
    }
    if letter == CANDRABINDU {
        for (w, cost) in [("^", 0), ("", 3), ("n", 8)] {
            if let Some(more) = reads(keys, w) {
                out.push(Step {
                    used: w.len(),
                    cost: cost + more,
                    context: c,
                });
            }
        }
        return;
    }
    let consonant = is_consonant(letter);
    let next = Context {
        open: consonant,
        joined: false,
        doubled: false,
        phola: c.joined && letter == b('য'),
        last: letter,
    };
    let own: &[(&str, i32)] = if !c.open || is_sign(letter) {
        &[("", 0)]
    } else if c.phola {
        &[("o", 0), ("", 7), ("a", 6), ("e", 8)]
    } else {
        &[("o", 0), ("", 7), ("a", 8)]
    };
    let table = if c.joined {
        joined_ways(letter, c)
    } else {
        ways(letter)
    };
    for &(vowel, first) in own {
        if reads(keys, vowel).is_none() {
            continue;
        }
        let rest = &keys[vowel.len()..];
        let mut add = |w: &str, skip: usize, cost: i32, doubled: bool| {
            if let Some(more) = rest.get(skip..).and_then(|r| reads(r, w)) {
                out.push(Step {
                    used: vowel.len() + skip + w.len(),
                    cost: first + cost + more,
                    context: Context { doubled, ..next },
                });
            }
        };
        for &(w, cost) in table {
            add(
                w,
                0,
                cost,
                w == "x" || (!consonant && matches!(w, "i" | "y") && LONG_I.contains(&letter)),
            );
            let double =
                rest.len() > w.len() && rest[0].eq_ignore_ascii_case(rest.get(1).unwrap_or(&0));
            if consonant && !w.is_empty() && w != "x" {
                // "ssh" and "shsh" are both a double "sh".
                if double {
                    add(w, 1, cost + 8, true);
                } else if w.len() == 2 && rest.starts_with(w.as_bytes()) {
                    add(w, 2, cost + 8, true);
                }
            }
        }
        if c.phola && letter == b('া') {
            for (w, cost) in [("ae", 2), ("e", 8), ("ea", 6)] {
                add(w, 0, cost, false);
            }
        }
        // "i" said as আই, as in "tiger".
        if c.doubled && letter == b('ই') {
            add("", 0, 0, false);
        }
        // ও\u{09df}া is one sound: "wa", "oa", "owa".
        if letter == b('\u{09df}') && (c.last == b('ও') || c.last == b('ো')) {
            add("", 0, 2, false);
            add("w", 0, 2, false);
        }
        // One letter typed where Bangla has it twice.
        if c.joined && letter == c.last {
            add("", 0, 14, false);
        }
    }
}

/// What the keys left over at the end of a word cost, if they can be its last vowel.
pub fn finish(c: Context, keys: &[u8]) -> Option<i32> {
    match keys {
        [] => Some(0),
        // Silent, in words that came from English: "code", "plate".
        b"e" if c.open => Some(20),
        b"o" if c.open => Some(if c.phola || c.last == 0 { 0 } else { 3 }),
        b"a" if c.open => Some(if c.phola { 6 } else { 22 }),
        _ => None,
    }
}
