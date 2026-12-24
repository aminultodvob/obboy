//! The common conjuncts of a consonant, offered when its key is held. Chosen by how often
//! they come in the word file (`examples/tables.rs`), most often first.

/// Each with its spelling in Avro, so that a picked one can still take a vowel.
const ALL: &[(char, &[(&str, &str)])] = &[
    (
        'ক',
        &[
            ("ক্ষ", "kkh"),
            ("ক্ত", "kt"),
            ("ক্র", "kr"),
            ("ক্ল", "kl"),
            ("ক্স", "ks"),
        ],
    ),
    ('খ', &[("খ্য", "khy"), ("ক্ষ", "kkh"), ("ঙ্খ", "Ngkh")]),
    (
        'গ',
        &[
            ("গ্র", "gr"),
            ("ঙ্গ", "Ngg"),
            ("গ্য", "gy"),
            ("গ্ন", "gn"),
            ("গ্ধ", "gdh"),
        ],
    ),
    ('ঘ', &[("ঘ্র", "ghr"), ("ঘ্ন", "ghn"), ("ঙ্ঘ", "Nggh")]),
    ('ঙ', &[("ঙ্গ", "Ngg"), ("ঙ্ক", "Ngk"), ("ঙ্খ", "Ngkh")]),
    (
        'চ',
        &[("চ্ছ", "cch"), ("চ্চ", "cc"), ("ঞ্চ", "NGc"), ("শ্চ", "shc")],
    ),
    ('ছ', &[("চ্ছ", "cch"), ("ঞ্ছ", "NGch")]),
    (
        'জ',
        &[
            ("জ্ঞ", "jNG"),
            ("জ্য", "jy"),
            ("ঞ্জ", "NGj"),
            ("জ্জ", "jj"),
            ("জ্ব", "jw"),
        ],
    ),
    ('ঞ', &[("ঞ্চ", "NGc"), ("ঞ্জ", "NGj"), ("জ্ঞ", "jNG")]),
    (
        'ট',
        &[
            ("ট্র", "Tr"),
            ("ষ্ট", "ShT"),
            ("স্ট", "sT"),
            ("ন্ট", "nT"),
            ("ট্ট", "TT"),
        ],
    ),
    ('ঠ', &[("ষ্ঠ", "ShTh"), ("ণ্ঠ", "NTh")]),
    (
        'ড',
        &[("ন্ড", "nD"), ("ণ্ড", "ND"), ("ড্র", "Dr"), ("ড্ড", "DD")],
    ),
    (
        'ণ',
        &[
            ("ণ্ড", "ND"),
            ("ণ্ট", "NT"),
            ("ণ্ঠ", "NTh"),
            ("ণ্য", "Ny"),
            ("র্ণ", "rrN"),
        ],
    ),
    (
        'ত',
        &[
            ("ত্র", "tr"),
            ("ন্ত", "nt"),
            ("ত্য", "ty"),
            ("ত্ত", "tt"),
            ("ত্ব", "tw"),
        ],
    ),
    ('থ', &[("স্থ", "sth"), ("র্থ", "rrth"), ("থ্য", "thy")]),
    (
        'দ',
        &[
            ("দ্ধ", "ddh"),
            ("ন্দ", "nd"),
            ("দ্য", "dy"),
            ("দ্ব", "dw"),
            ("দ্র", "dr"),
        ],
    ),
    (
        'ধ',
        &[("ধ্য", "dhy"), ("দ্ধ", "ddh"), ("ন্ধ", "ndh"), ("ধ্ব", "dhw")],
    ),
    (
        'ন',
        &[
            ("ন্ত", "nt"),
            ("ন্য", "ny"),
            ("ন্দ", "nd"),
            ("ন্ন", "nn"),
            ("ন্ধ", "ndh"),
        ],
    ),
    (
        'প',
        &[
            ("প্র", "pr"),
            ("ম্প", "mp"),
            ("ল্প", "lp"),
            ("প্ত", "pt"),
            ("প্ল", "pl"),
        ],
    ),
    ('ফ', &[("ফ্র", "phr"), ("ফ্ল", "phl"), ("স্ফ", "sph")]),
    (
        'ব',
        &[
            ("ব্য", "by"),
            ("ব্র", "br"),
            ("ম্ব", "mb"),
            ("ব্দ", "bd"),
            ("ব্ব", "bb"),
        ],
    ),
    ('ভ', &[("ম্ভ", "mbh"), ("ভ্য", "bhy"), ("ভ্র", "bhr")]),
    (
        'ম',
        &[
            ("ম্প", "mp"),
            ("ম্য", "my"),
            ("ম্ব", "mb"),
            ("ম্ম", "mm"),
            ("ম্ভ", "mbh"),
        ],
    ),
    ('য', &[("র্য", "rrz"), ("য্য", "zy")]),
    (
        'র',
        &[
            ("প্র", "pr"),
            ("ত্র", "tr"),
            ("র্ত", "rrt"),
            ("র্ম", "rrm"),
            ("র্ক", "rrk"),
        ],
    ),
    (
        'ল',
        &[
            ("ল্প", "lp"),
            ("ল্ল", "ll"),
            ("ল্য", "ly"),
            ("ল্ট", "lT"),
            ("ল্ড", "lD"),
        ],
    ),
    (
        'শ',
        &[
            ("শ্ব", "shw"),
            ("শ্র", "shr"),
            ("শ্চ", "shc"),
            ("শ্য", "shy"),
            ("শ্ন", "shn"),
        ],
    ),
    (
        'ষ',
        &[
            ("ক্ষ", "kkh"),
            ("ষ্ট", "ShT"),
            ("ষ্ঠ", "ShTh"),
            ("ষ্ণ", "ShN"),
            ("ষ্ক", "Shk"),
        ],
    ),
    (
        'স',
        &[
            ("স্থ", "sth"),
            ("স্ত", "st"),
            ("স্ব", "sw"),
            ("স্ট", "sT"),
            ("স্ক", "sk"),
        ],
    ),
    (
        'হ',
        &[("হ্য", "hy"), ("হ্ন", "hn"), ("হ্র", "hr"), ("হ্ম", "hm")],
    ),
];

pub fn of(consonant: char) -> impl Iterator<Item = &'static str> {
    let list = ALL
        .iter()
        .find(|x| x.0 == consonant)
        .map_or(&[][..], |x| x.1);
    list.iter().map(|x| x.0)
}

/// Other parts of a word that a held key or the symbol pages offer.
const SIGNS: &[(&str, &str)] = &[("র\u{200d}্য", "rZ"), ("ৎ", "t``"), ("ঃ", ":"), ("ঁ", "^")];

/// How Avro spells it.
pub fn keys(conjunct: &str) -> Option<&'static str> {
    let mut all = ALL.iter().flat_map(|x| x.1).chain(SIGNS);
    all.find(|x| x.0 == conjunct).map(|x| x.1)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::avro::Avro;

    #[test]
    fn spelt_as_avro_spells_them() {
        let a = Avro::new();
        for (_, list) in ALL {
            for (c, keys) in *list {
                assert_eq!(&a.convert(keys), c);
                assert_eq!(a.convert(&format!("ko{keys}a")), format!("ক{c}া"));
            }
        }
        for (sign, keys) in SIGNS {
            assert_eq!(a.convert(&format!("ko{keys}")), format!("ক{sign}"));
        }
    }
}
