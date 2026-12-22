//! Try the core in a terminal: type keys, press Enter, see every step.
//! `cargo run --bin obboy-type`. Add `probhat` or `english` for those layouts.
use obboy_core::{Event, Layout, Session};
use std::io::{self, BufRead, Write};

fn main() -> io::Result<()> {
    let layout = match std::env::args().nth(1).as_deref() {
        Some("probhat") => Layout::Probhat,
        Some("english") => Layout::English,
        _ => Layout::Phonetic,
    };
    println!(
        "{layout:?}. Type keys and press Enter. '<' at the start of a line is Backspace per '<'."
    );
    let mut s = Session::new();
    s.apply(Event::Layout(layout));
    let mut done = String::new();
    for line in io::stdin().lock().lines() {
        let line = line?;
        let erase = line.chars().take_while(|&c| c == '<').count();
        let events = (0..erase)
            .map(|_| Event::Backspace { selection: false })
            .chain(line.chars().skip(erase).map(|c| match c {
                ' ' => Event::Space,
                c => Event::Key(c),
            }));
        for e in events {
            let r = s.apply(e);
            for _ in 0..r.delete {
                done.pop();
            }
            done.push_str(&r.commit);
            println!("  {done}[{}]  {}", r.composing, r.candidates.join(" | "));
        }
        io::stdout().flush()?;
    }
    Ok(())
}
