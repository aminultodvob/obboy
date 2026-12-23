//! Which key is likely to come next, so that its target can grow. Counted from the word
//! files by `examples/tables.rs`; nothing a person types changes it.

use crate::probhat;
use crate::session::Layout;

/// The 26 letters, then the keys that write letters only in Probhat.
pub const KEYS: usize = 29;
/// The start of a word, then every key.
pub const STATES: usize = KEYS + 1;

static PAIRS: &[u8; 3 * KEYS * STATES] = include_bytes!("pairs.bin");

/// The place of a key, whether shifted or not.
pub fn key(k: u8) -> Option<usize> {
    Some(match k {
        b'a'..=b'z' => (k - b'a') as usize,
        b'A'..=b'Z' => (k - b'A') as usize,
        b'[' | b'{' => 26,
        b']' | b'}' => 27,
        b'/' | b'*' => 28,
        _ => return None,
    })
}

/// The Probhat key that writes `c`.
fn on(c: char) -> Option<u8> {
    (b' '..=b'~').find(|&k| probhat::map(k as char) == Some(c))
}

/// How unlikely `next` is after `last`, the character typed before it: 16 for every halving.
/// None if that is not known.
pub fn unlikely(layout: Layout, last: Option<char>, next: char) -> Option<u8> {
    let table = match layout {
        Layout::Phonetic => 0,
        Layout::Probhat => 1,
        Layout::English => 2,
        Layout::Number => return None,
    };
    let last = match last {
        Some(c) if layout == Layout::Probhat => on(c),
        Some(c) => u8::try_from(c).ok(),
        None => None,
    };
    let state = last.and_then(key).map_or(0, |k| k + 1);
    let k = key(u8::try_from(next).ok()?)?;
    Some(PAIRS[(table * STATES + state) * KEYS + k])
}
