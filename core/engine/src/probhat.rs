//! Probhat, a fixed layout (SPEC 4.2). Keys are named by the character the
//! same key types on a US computer keyboard, so Shift+f is `F`.

pub fn map(key: char) -> Option<char> {
    Some(match key {
        'q' => 'দ',
        'Q' => 'ধ',
        'w' => '\u{09c2}',
        'W' => 'ঊ',
        'e' => '\u{09c0}',
        'E' => 'ঈ',
        'r' => 'র',
        'R' => '\u{09dc}',
        't' => 'ট',
        'T' => 'ঠ',
        'y' => 'এ',
        'Y' => 'ঐ',
        'u' => '\u{09c1}',
        'U' => 'উ',
        'i' => '\u{09bf}',
        'I' => 'ই',
        'o' => 'ও',
        'O' => 'ঔ',
        'p' => 'প',
        'P' => 'ফ',
        'a' => '\u{09be}',
        'A' => 'অ',
        's' => 'স',
        'S' => 'ষ',
        'd' => 'ড',
        'D' => 'ঢ',
        'f' => 'ত',
        'F' => 'থ',
        'g' => 'গ',
        'G' => 'ঘ',
        'h' => 'হ',
        'H' => '\u{0983}',
        'j' => 'জ',
        'J' => 'ঝ',
        'k' => 'ক',
        'K' => 'খ',
        'l' => 'ল',
        'L' => '\u{0982}',
        'z' => '\u{09df}',
        'Z' => 'য',
        'x' => 'শ',
        'X' => '\u{09dd}',
        'c' => 'চ',
        'C' => 'ছ',
        'v' => 'আ',
        'V' => 'ঋ',
        'b' => 'ব',
        'B' => 'ভ',
        'n' => 'ন',
        'N' => 'ণ',
        'm' => 'ম',
        'M' => 'ঙ',
        '<' => '\u{09c3}',
        '.' => '।',
        '>' => '\u{0981}',
        '[' => '\u{09c7}',
        '{' => '\u{09c8}',
        ']' => '\u{09cb}',
        '}' => '\u{09cc}',
        '/' => '\u{09cd}',
        '&' => 'ঞ',
        '*' => 'ৎ',
        '\\' => '\u{200c}',
        '`' => '\u{200d}',
        '$' => '৳',
        '0'..='9' => bangla_digit(key),
        _ => return None,
    })
}

pub fn bangla_digit(c: char) -> char {
    match c {
        '0'..='9' => char::from_u32(c as u32 - '0' as u32 + 0x09e6).unwrap_or(c),
        _ => c,
    }
}

pub fn english_digit(c: char) -> char {
    match c {
        '০'..='৯' => char::from_u32(c as u32 - 0x09e6 + '0' as u32).unwrap_or(c),
        _ => c,
    }
}
