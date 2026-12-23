//! Where the cursor may stand: between the letters a reader sees, so never
//! inside a conjunct, between a letter and its vowel sign, or inside an emoji.

const HASANTA: char = '\u{9cd}';
const ZWNJ: char = '\u{200c}';
const ZWJ: char = '\u{200d}';

/// UTF-16 units from the end of `before` back to the previous place.
pub fn step_back(before: &str) -> usize {
    letters(before).last().map_or(0, units)
}

/// UTF-16 units from the start of `after` to the next place.
pub fn step_forward(after: &str) -> usize {
    letters(after).next().map_or(0, units)
}

/// UTF-16 units from the end of `before` back over `n` words and the spaces after them.
/// A new line stands alone.
pub fn words_back(before: &str, n: usize) -> usize {
    let mut rest = before;
    for _ in 0..n {
        let word = rest.trim_end_matches([' ', '\u{a0}']);
        if let Some(line) = word.strip_suffix('\n') {
            rest = line;
            continue;
        }
        rest = word.trim_end_matches(|c: char| !c.is_whitespace());
    }
    units(&before[rest.len()..])
}

fn units(s: &str) -> usize {
    s.encode_utf16().count()
}

fn letters(text: &str) -> impl Iterator<Item = &str> {
    let mut rest = text;
    std::iter::from_fn(move || {
        let mut chars = rest.char_indices();
        let (_, mut last) = chars.next()?;
        let mut flags = usize::from(is_flag(last));
        let mut end = rest.len();
        for (at, c) in chars {
            let joins = is_mark(c)
                || last == HASANTA && is_consonant(c)
                || last == ZWJ && !c.is_ascii() && !is_consonant(c)
                || last == '\r' && c == '\n'
                || is_flag(c) && flags == 1;
            if !joins {
                end = at;
                break;
            }
            flags += usize::from(is_flag(c));
            // র‍্য has the joiner before the hasanta, ক্‍ষ after it.
            if !(c == ZWJ && last == HASANTA) {
                last = c;
            }
        }
        let (letter, after) = rest.split_at(end);
        rest = after;
        Some(letter)
    })
}

fn is_flag(c: char) -> bool {
    ('\u{1f1e6}'..='\u{1f1ff}').contains(&c)
}

fn is_consonant(c: char) -> bool {
    matches!(c, '\u{995}'..='\u{9b9}' | '\u{9dc}'..='\u{9df}' | '\u{9f0}' | '\u{9f1}')
}

/// Drawn on or with the character before it.
fn is_mark(c: char) -> bool {
    matches!(c,
        '\u{981}'..='\u{983}' | '\u{9bc}' | '\u{9be}'..='\u{9cd}' | '\u{9d7}' | '\u{9e2}' | '\u{9e3}' | '\u{9fe}'
        | '\u{300}'..='\u{36f}' | '\u{20d0}'..='\u{20ff}' | '\u{fe00}'..='\u{fe0f}'
        | ZWNJ | ZWJ | '\u{1f3fb}'..='\u{1f3ff}' | '\u{e0020}'..='\u{e007f}')
}
