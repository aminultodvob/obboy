//! `testdata/golden_avro_strict.tsv` is the law for strict mode.
use obboy_core::{avro::Avro, Event, Layout, Session};

fn rows() -> Vec<(String, String)> {
    include_str!("../../../testdata/golden_avro_strict.tsv")
        .lines()
        .filter(|l| !l.starts_with('#') && !l.is_empty())
        .map(|l| l.split_once('\t').expect("two columns"))
        .map(|(a, b)| (a.to_string(), b.to_string()))
        .collect()
}

#[test]
fn strict_avro_matches_code_point_by_code_point() {
    let avro = Avro::new();
    let rows = rows();
    let wrong: Vec<_> = rows
        .iter()
        .map(|(keys, want)| (keys, want, avro.convert(keys)))
        .filter(|(_, want, got)| !want.chars().eq(got.chars()))
        .collect();
    assert!(wrong.is_empty(), "{} wrong: {wrong:?}", wrong.len());
    println!("strict golden: {0}/{0}", rows.len());
    assert!(rows.len() >= 186);
}

#[test]
fn typing_key_by_key_equals_converting_at_once() {
    for (keys, want) in rows() {
        let mut s = Session::new();
        s.apply(Event::Layout(Layout::Phonetic));
        let mut screen = String::new();
        for c in keys.chars() {
            let e = if c == ' ' {
                Event::Space
            } else {
                Event::Key(c)
            };
            screen.push_str(&s.apply(e).commit);
        }
        screen.push_str(s.composing());
        assert_eq!(screen, want, "typed {keys}");
    }
}
