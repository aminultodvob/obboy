//! Strict Avro Phonetic: okkhor's rules plus the shared rules of SPEC 4.4.

use okkhor::parser::Parser;

pub struct Avro(Parser);

impl Default for Avro {
    fn default() -> Self {
        Self::new()
    }
}

impl Avro {
    pub fn new() -> Self {
        Avro(Parser::new_phonetic())
    }

    /// Converts typed keys. Characters that are not ASCII pass through.
    pub fn convert(&self, keys: &str) -> String {
        let mut out = String::with_capacity(keys.len() * 3);
        let mut start = 0;
        let bytes = keys.as_bytes();
        for (i, c) in keys.char_indices() {
            // The parser slices by byte, so it must only ever see ASCII. A colon
            // after a digit is a time or a ratio (10:30), never a visarga.
            let colon = c == ':' && i > 0 && bytes[i - 1].is_ascii_digit();
            if colon || !c.is_ascii() {
                out.push_str(&self.0.convert(&keys[start..i]));
                out.push(c);
                start = i + c.len_utf8();
            }
        }
        out.push_str(&self.0.convert(&keys[start..]));
        out
    }

    /// What `key` would add after `keys`, or turn the last letter into.
    pub fn hint(&self, keys: &str, key: char) -> String {
        let now = self.convert(keys);
        let next = self.convert(&format!("{keys}{key}"));
        let same = now
            .chars()
            .zip(next.chars())
            .take_while(|(a, b)| a == b)
            .count();
        let new: Vec<char> = next.chars().skip(same).collect();
        let new = match new.split_first() {
            // A joined consonant is easier to read without its hasanta.
            Some(('\u{09cd}', rest)) if !rest.is_empty() => rest,
            _ => &new[..],
        };
        new[new.len().saturating_sub(3)..].iter().collect()
    }
}
