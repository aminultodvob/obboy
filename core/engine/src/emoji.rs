//! Every emoji in keyboard order, and search over their Bangla and English names.

use std::sync::OnceLock;

pub struct Emoji {
    pub group: u8,
    pub emoji: &'static str,
    /// The same emoji in five skin tones, separated by spaces. Often empty.
    pub tones: &'static str,
    /// Its names, one per language.
    names: String,
    tags: String,
}

/// Faces, people, nature, food, activities, travel, objects, symbols, flags.
pub const GROUPS: u8 = 9;

fn all() -> &'static [Emoji] {
    static ALL: OnceLock<Vec<Emoji>> = OnceLock::new();
    ALL.get_or_init(|| {
        include_str!("../../../data/emoji.tsv")
            .lines()
            .filter_map(|line| {
                let mut f = line.split('\t');
                let (group, emoji, tones) = (f.next()?.parse().ok()?, f.next()?, f.next()?);
                let (names, tags) = f.next()?.split_once('|')?;
                Some(Emoji {
                    group,
                    emoji,
                    tones,
                    names: fold(names),
                    tags: fold(tags),
                })
            })
            .collect()
    })
}

pub fn group(g: u8) -> impl Iterator<Item = &'static Emoji> {
    all().iter().filter(move |e| e.group == g)
}

/// Best matches first. `queries` are different readings of the same keys,
/// for example the Bangla and the English letters.
pub fn search(queries: &[&str], limit: usize) -> Vec<&'static Emoji> {
    let queries: Vec<String> = queries.iter().map(|q| fold(q.trim())).collect();
    let mut found: Vec<(u32, &Emoji)> = all()
        .iter()
        .filter_map(|e| {
            let score = queries.iter().filter_map(|q| rank(e, q)).min()?;
            Some((score, e))
        })
        .collect();
    // Stable, so equal matches keep keyboard order.
    found.sort_by_key(|f| f.0);
    found.truncate(limit);
    found.into_iter().map(|f| f.1).collect()
}

/// Lower is better. Every word of the query must start some word of the emoji.
fn rank(e: &Emoji, query: &str) -> Option<u32> {
    if query.is_empty() {
        return None;
    }
    if e.names.split(';').any(|n| n == query) {
        return Some(0);
    }
    let mut score = 0;
    for q in query.split_whitespace() {
        let mut best = None;
        for (at, w) in words(&e.names).enumerate() {
            if let Some(rest) = w.strip_prefix(q) {
                let s = 1 + 4 * !rest.is_empty() as u32 + (at > 0) as u32;
                best = Some(best.map_or(s, |b: u32| b.min(s)));
            }
        }
        for w in words(&e.tags) {
            if let Some(rest) = w.strip_prefix(q) {
                let s = 3 + 4 * !rest.is_empty() as u32;
                best = Some(best.map_or(s, |b: u32| b.min(s)));
            }
        }
        score += best?;
    }
    Some(score + 2 * !POPULAR.contains(e.emoji) as u32)
}

/// Emoji people use most, so that they win among equal matches.
const POPULAR: &str = "😂❤️😍🤣😊🙏💕😭😘👍😅👏😁🔥💔💖💙😢🤔😆🙄💪😉☺️👌🤗💜😔😎😇🌹🎉💞✌️✨😱😌🌸🙌😋💗💚😏💛🙂💓🤩😄😀🖤😃💯🙈🎶😒🤭❣️🥰🥺😡🇧🇩🌙☕🍚🐟";

fn words(s: &str) -> impl Iterator<Item = &str> {
    s.split([' ', ';', ':', '-', ',']).filter(|w| !w.is_empty())
}

/// Makes spellings that sound alike equal, so a loosely typed word still finds
/// its emoji. Used on both sides, never shown.
fn fold(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.chars() {
        let c = match c {
            // hasanta, nukta, joiners, chandrabindu
            '\u{9cd}' | '\u{9bc}' | '\u{200c}' | '\u{200d}' | '\u{981}' => continue,
            'ী' => 'ি',
            'ূ' => 'ু',
            'ঈ' => 'ই',
            'ঊ' => 'উ',
            'শ' | 'ষ' => 'স',
            'ণ' => 'ন',
            'ট' => 'ত',
            'ঠ' => 'থ',
            'ড' | '\u{9dc}' => 'দ',
            'ঢ' | '\u{9dd}' => 'ধ',
            'য' | '\u{9df}' => 'জ',
            c => c,
        };
        out.extend(c.to_lowercase());
    }
    out
}
