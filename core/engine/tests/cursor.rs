//! The cursor moves by what a reader sees as one letter.
use obboy_core::cursor::{step_back, step_forward};

fn forward(text: &str) -> Vec<String> {
    let units: Vec<u16> = text.encode_utf16().collect();
    let mut at = 0;
    let mut out = vec![];
    while at < units.len() {
        let n = step_forward(&String::from_utf16(&units[at..]).unwrap());
        out.push(String::from_utf16(&units[at..at + n]).unwrap());
        at += n;
    }
    out
}

fn back(text: &str) -> Vec<String> {
    let units: Vec<u16> = text.encode_utf16().collect();
    let mut at = units.len();
    let mut out = vec![];
    while at > 0 {
        let n = step_back(&String::from_utf16(&units[..at]).unwrap());
        out.insert(0, String::from_utf16(&units[at - n..at]).unwrap());
        at -= n;
    }
    out
}

#[test]
fn never_inside_a_letter() {
    for (text, letters) in [
        ("আমার", vec!["আ", "মা", "র"]),
        ("পরীক্ষা", vec!["প", "রী", "ক্ষা"]),
        ("চাঁদ", vec!["চাঁ", "দ"]),
        ("স্ত্রী", vec!["স্ত্রী"]),
        // A joiner keeps র‍্য together. A non-joiner after hasanta keeps two letters apart.
        ("র‍্যাব", vec!["র‍্যা", "ব"]),
        ("ক্‌ষ", vec!["ক্‌", "ষ"]),
        // য with a separate nukta, as some sites write it.
        ("য\u{9bc}া", vec!["য\u{9bc}া"]),
        ("ok বা", vec!["o", "k", " ", "বা"]),
        ("e\u{301}x", vec!["e\u{301}", "x"]),
        ("a\r\nb", vec!["a", "\r\n", "b"]),
        ("👍🏽👨‍👩‍👧🇧🇩🇧🇩❤️", vec!["👍🏽", "👨‍👩‍👧", "🇧🇩", "🇧🇩", "❤️"]),
    ] {
        assert_eq!(forward(text), letters, "{text}");
        assert_eq!(back(text), letters, "{text}");
    }
}

#[test]
fn nothing_to_step_over() {
    assert_eq!(step_back(""), 0);
    assert_eq!(step_forward(""), 0);
}
