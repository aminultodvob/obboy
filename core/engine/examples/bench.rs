//! Time for one key press through the state machine, and for all key hints.
use obboy_core::{Event, Layout, Session};
use std::time::{Duration, Instant};

fn report(name: &str, mut t: Vec<Duration>) {
    t.sort();
    let at = |p: usize| t[(t.len() - 1) * p / 1000];
    println!(
        "{name:<22} p50 {:>9.2?}  p95 {:>9.2?}  p99.9 {:>9.2?}  ({} samples)",
        at(500),
        at(950),
        at(999),
        t.len()
    );
}

fn main() {
    let words: Vec<&str> = include_str!("../../../testdata/golden_avro_strict.tsv")
        .lines()
        .filter(|l| !l.starts_with('#'))
        .filter_map(|l| l.split('\t').next())
        .collect();
    for layout in [Layout::Phonetic, Layout::Probhat, Layout::English] {
        let mut s = Session::new();
        s.apply(Event::Layout(layout));
        let (mut keys, mut hints) = (vec![], vec![]);
        for _ in 0..200 {
            for w in &words {
                for c in w.chars() {
                    let e = if c == ' ' {
                        Event::Space
                    } else {
                        Event::Key(c)
                    };
                    let t = Instant::now();
                    std::hint::black_box(s.apply(e));
                    keys.push(t.elapsed());
                }
                if layout == Layout::Phonetic {
                    let t = Instant::now();
                    for c in 'a'..='z' {
                        std::hint::black_box(s.hint(c));
                    }
                    hints.push(t.elapsed());
                }
                s.apply(Event::Space);
            }
        }
        report(&format!("{layout:?} key"), keys);
        if !hints.is_empty() {
            report("26 hints", hints);
        }
    }
}
