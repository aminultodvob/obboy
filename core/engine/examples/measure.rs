//! How often the right word comes first, and how fast.
//! `cargo run --release --example measure -- WORDS.dict LIST.tsv [show]`
//! The list has the typed letters in column 1 and the wanted word in the last one, `|` between choices.
use obboy_core::avro::Avro;
use obboy_core::{dict::Dict, suggest::Script, Ask, Engine, Job};
use std::time::Instant;

fn main() {
    let a: Vec<String> = std::env::args().collect();
    let data = std::fs::read(&a[1]).expect("word file").leak();
    let mut e = Engine {
        bangla: Dict::new(data),
        ..Engine::default()
    };
    let known_word = |e: &Engine, w: &str| e.bangla.as_ref().unwrap().find(w).is_some();
    let avro = Avro::new();
    let ask = |e: &mut Engine, keys: &str| {
        let ask = Ask {
            script: Script::Latin,
            keys: keys.into(),
            exact: avro.convert(keys),
            before: None,
            head: String::new(),
            tail: String::new(),
            smart: true,
        };
        e.work(Job::Suggest(0, ask)).unwrap().offers
    };
    let list = std::fs::read_to_string(&a[2]).expect("list");
    let show = a.get(3).is_some();
    let (mut n, mut first, mut third, mut known) = (0, 0, 0, 0);
    let mut time = vec![];
    for l in list
        .lines()
        .filter(|l| !l.starts_with('#') && !l.is_empty())
    {
        let f: Vec<&str> = l.split('\t').collect();
        let want: Vec<&str> = f[f.len() - 1].split('|').collect();
        for i in 1..=f[0].len() {
            let t = Instant::now();
            std::hint::black_box(ask(&mut e, &f[0][..i]));
            time.push(t.elapsed());
        }
        let r = ask(&mut e, f[0]);
        n += 1;
        known += want.iter().any(|w| known_word(&e, w)) as u32;
        let at = r.iter().position(|x| want.contains(&x.as_str()));
        first += (at == Some(0)) as u32;
        third += at.is_some_and(|i| i < 3) as u32;
        if show && at != Some(0) {
            println!("{} want {} at {at:?}: {}", f[0], want[0], r.join(", "));
        }
    }
    time.sort();
    let p = |x: usize| time[(time.len() - 1) * x / 100];
    println!(
        "{n} words, {known} in the file. first {:.1}%, in top 3 {:.1}%. p50 {:?} p95 {:?} max {:?}",
        first as f64 * 100. / n as f64,
        third as f64 * 100. / n as f64,
        p(50),
        p(95),
        p(100)
    );
}
