//! Counts, over the word files, which key follows which, for the forgiving targets, and which
//! conjuncts are common, to choose the ones a held key offers.
//! `cargo run --release --example tables -- BN.dict EN.dict engine/src/pairs.bin`
use obboy_core::{dict::Dict, probhat, spell, touch};
use std::collections::HashMap;

fn walk(d: &Dict, at: u32, word: &mut Vec<char>, f: &mut impl FnMut(&[char], f64)) {
    let n = d.node(at);
    if n.own > 0 {
        f(word, 2f64.powf((n.own as f64 - 1.) / 12.));
    }
    let kids: Vec<_> = d.children(at).collect();
    for k in kids {
        word.push(obboy_core::dict::character(k.letter));
        walk(d, k.at, word, f);
        word.pop();
    }
}

fn main() {
    let a: Vec<String> = std::env::args().collect();
    let open =
        |i: usize| Dict::new(std::fs::read(&a[i]).expect("word file").leak()).expect("words");
    let (bn, en) = (open(1), open(2));
    let mut tables = vec![vec![[0f64; touch::KEYS]; touch::STATES]; 3];
    let mut add = |t: usize, keys: &[u8], n: f64| {
        let mut before = 0;
        for k in keys.iter().filter_map(|&k| touch::key(k)) {
            tables[t][before][k] += n;
            before = k + 1;
        }
    };
    let on: HashMap<char, u8> = (b' '..=b'~')
        .rev()
        .filter_map(|k| Some((probhat::map(k as char)?, k)))
        .collect();
    let mut conjuncts: HashMap<String, f64> = HashMap::new();
    walk(&bn, 0, &mut vec![], &mut |w, n| {
        add(0, spell::usual(w).as_bytes(), n);
        let keys: Vec<u8> = w.iter().filter_map(|c| on.get(c).copied()).collect();
        add(1, &keys, n);
        let mut i = 0;
        while i < w.len() {
            let mut j = i;
            while j + 2 < w.len() && w[j + 1] == '\u{9cd}' && w[j + 2] != '\u{200d}' {
                j += 2;
            }
            if j > i && w[i] != '\u{200d}' {
                *conjuncts.entry(w[i..=j].iter().collect()).or_default() += n;
            }
            i = j + 1;
        }
    });
    walk(&en, 0, &mut vec![], &mut |w, n| {
        add(2, w.iter().collect::<String>().as_bytes(), n)
    });
    let mut out = Vec::new();
    for t in &tables {
        for row in t {
            // A little of everything: no key is ever impossible.
            let sum: f64 = row.iter().sum::<f64>().max(1.);
            for n in row {
                let p = 0.97 * n / sum + 0.03 / touch::KEYS as f64;
                out.push((-p.log2() * 16.).min(255.) as u8);
            }
        }
    }
    std::fs::write(&a[3], &out).expect("table");
    let mut by: HashMap<char, Vec<(String, f64)>> = HashMap::new();
    for (c, n) in conjuncts {
        by.entry(c.chars().next().unwrap())
            .or_default()
            .push((c, n));
    }
    let mut by: Vec<_> = by.into_iter().collect();
    by.sort_by_key(|x| x.0);
    for (_, mut l) in by {
        l.sort_by(|a, b| b.1.total_cmp(&a.1));
        let all: Vec<String> = l
            .iter()
            .take(9)
            .map(|(c, n)| format!("{c} {n:.0}"))
            .collect();
        println!("{}", all.join("  "));
    }
}
