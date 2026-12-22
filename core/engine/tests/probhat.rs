//! Every key of SPEC 4.2, both states, plus digits.
use obboy_core::{probhat, Event, Layout, Session};

/// key, its shifted key, normal output, shifted output
const TABLE: &[(char, char, char, char)] = &[
    ('q', 'Q', '\u{09a6}', '\u{09a7}'),
    ('w', 'W', '\u{09c2}', '\u{098a}'),
    ('e', 'E', '\u{09c0}', '\u{0988}'),
    ('r', 'R', '\u{09b0}', '\u{09dc}'),
    ('t', 'T', '\u{099f}', '\u{09a0}'),
    ('y', 'Y', '\u{098f}', '\u{0990}'),
    ('u', 'U', '\u{09c1}', '\u{0989}'),
    ('i', 'I', '\u{09bf}', '\u{0987}'),
    ('o', 'O', '\u{0993}', '\u{0994}'),
    ('p', 'P', '\u{09aa}', '\u{09ab}'),
    ('a', 'A', '\u{09be}', '\u{0985}'),
    ('s', 'S', '\u{09b8}', '\u{09b7}'),
    ('d', 'D', '\u{09a1}', '\u{09a2}'),
    ('f', 'F', '\u{09a4}', '\u{09a5}'),
    ('g', 'G', '\u{0997}', '\u{0998}'),
    ('h', 'H', '\u{09b9}', '\u{0983}'),
    ('j', 'J', '\u{099c}', '\u{099d}'),
    ('k', 'K', '\u{0995}', '\u{0996}'),
    ('l', 'L', '\u{09b2}', '\u{0982}'),
    ('z', 'Z', '\u{09df}', '\u{09af}'),
    ('x', 'X', '\u{09b6}', '\u{09dd}'),
    ('c', 'C', '\u{099a}', '\u{099b}'),
    ('v', 'V', '\u{0986}', '\u{098b}'),
    ('b', 'B', '\u{09ac}', '\u{09ad}'),
    ('n', 'N', '\u{09a8}', '\u{09a3}'),
    ('m', 'M', '\u{09ae}', '\u{0999}'),
    (',', '<', ',', '\u{09c3}'),
    ('.', '>', '\u{0964}', '\u{0981}'),
    ('[', '{', '\u{09c7}', '\u{09c8}'),
    (']', '}', '\u{09cb}', '\u{09cc}'),
    ('/', '?', '\u{09cd}', '?'),
];
const SINGLE: &[(char, char)] = &[
    ('&', '\u{099e}'),
    ('*', '\u{09ce}'),
    ('\\', '\u{200c}'),
    ('`', '\u{200d}'),
];

#[test]
fn every_key_writes_its_character() {
    let mut pairs: Vec<(char, char)> = SINGLE.to_vec();
    for &(k, s, a, b) in TABLE {
        pairs.extend([(k, a), (s, b)]);
    }
    for (i, d) in ('0'..='9').enumerate() {
        pairs.push((d, char::from_u32(0x09e6 + i as u32).unwrap()));
    }
    for (key, want) in pairs {
        assert_eq!(probhat::map(key).unwrap_or(key), want, "table, key {key}");
        let mut s = Session::new();
        s.apply(Event::Layout(Layout::Probhat));
        let r = s.apply(Event::Key(key));
        assert_eq!(r.commit, want.to_string(), "session, key {key}");
        assert!(s.composing().is_empty());
    }
}
