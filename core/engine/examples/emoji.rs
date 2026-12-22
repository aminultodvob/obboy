//! `cargo run --example emoji হাসি love` prints what a search finds.
use obboy_core::emoji::search;

fn main() {
    for q in std::env::args().skip(1) {
        let t = std::time::Instant::now();
        let found: Vec<_> = search(&[&q], 14).iter().map(|e| e.emoji).collect();
        println!("{q}: {}  ({:?})", found.join(" "), t.elapsed());
    }
}
