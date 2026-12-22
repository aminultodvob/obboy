use obboy_core::emoji::{group, search, GROUPS};

fn first(q: &str, n: usize) -> Vec<&'static str> {
    search(&[q], n).iter().map(|e| e.emoji).collect()
}

#[test]
fn has_the_whole_set() {
    let all: usize = (0..GROUPS).map(|g| group(g).count()).sum();
    assert!(all > 1900, "{all}");
    assert_eq!(group(0).next().unwrap().emoji, "😀");
    let thumb = group(1).find(|e| e.emoji == "👍").unwrap();
    assert_eq!(thumb.tones.split(' ').count(), 5);
    assert!(group(GROUPS).next().is_none());
}

#[test]
fn finds_by_english() {
    assert!(first("love", 12).contains(&"❤️"));
    assert!(first("LAUGH", 12).contains(&"😂"));
    assert!(first("thumbs u", 3).contains(&"👍"));
    assert_eq!(first("tiger", 1), ["🐅"]);
}

#[test]
fn finds_by_bangla_however_loosely_it_is_spelt() {
    assert!(first("হাসি", 40).contains(&"😂"));
    assert_eq!(first("বাংলাদেশ", 1), ["🇧🇩"]);
    // What strict Avro makes of `bagh`, `taka` and `phul`.
    assert!(first("বাঘ", 5).contains(&"🐅"));
    assert!(!first("তাকা", 5).is_empty(), "taka");
    assert!(!first("ফুল", 5).is_empty());
}

#[test]
fn an_empty_or_unknown_search_finds_nothing() {
    assert!(search(&[""], 9).is_empty());
    assert!(search(&["  "], 9).is_empty());
    assert!(search(&["qqzzx"], 9).is_empty());
}

#[test]
fn several_readings_do_not_repeat_a_result() {
    let r = search(&["লভে", "love"], 40);
    let mut names: Vec<_> = r.iter().map(|e| e.emoji).collect();
    names.sort();
    names.dedup();
    assert_eq!(names.len(), r.len());
    assert!(names.contains(&"❤️"));
}
