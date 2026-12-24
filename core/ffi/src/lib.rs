//! The boundary between the core and the two apps.
//!
//! The app owns every buffer. An event's text goes in as UTF-8, a result comes
//! out as bytes, and no pointer to Rust memory is ever handed over.
//! A panic is caught here, clears the session and never prints typed text.
//!
//! Result, little endian:
//! ```text
//! u32 generation | u8 flags | u8 layout | u16 count of candidates
//! u32 UTF-16 units to delete
//! u32 length + UTF-8   commit
//! u32 length + UTF-8   composing
//! u32 length + UTF-8   each candidate
//! ```

use obboy_core::dict::Dict;
use obboy_core::user::User;
use obboy_core::{
    Assist, Capitals, Digits, Engine, Event, Field, Job, Layout, Output, Reply, Session,
};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Arc, Mutex, MutexGuard};

pub mod jni;

pub const FLAG_FINISH: u8 = 1;
pub const FLAG_REPLACE_SELECTION: u8 = 2;
pub const FLAG_DELETE_KEY: u8 = 4;
pub const FLAG_CAPITAL: u8 = 8;
/// The candidates guess at the next word.
pub const FLAG_NEXT: u8 = 16;
/// There is work: call [`ob_work`] on the other thread.
pub const FLAG_WORK: u8 = 32;

/// What the two threads share. The main thread only ever waits for the two short lists,
/// never for the engine.
#[derive(Default)]
pub struct Worker {
    jobs: Mutex<Vec<Job>>,
    reply: Mutex<Option<Reply>>,
    engine: Mutex<Engine>,
}

fn open<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|e| e.into_inner())
}

impl Worker {
    /// Does what is waiting. Only the last question still matters. True if there is a reply.
    pub fn work(&self) -> bool {
        let mut jobs = std::mem::take(&mut *open(&self.jobs));
        let last = jobs.iter().rposition(|j| matches!(j, Job::Suggest(..)));
        let ask = last.map(|i| jobs.remove(i));
        let mut e = open(&self.engine);
        let mut run = |job| {
            catch_unwind(AssertUnwindSafe(|| e.work(job)))
                .ok()
                .flatten()
        };
        for j in jobs {
            if !matches!(j, Job::Suggest(..)) {
                run(j);
            }
        }
        let Some(reply) = ask.and_then(run) else {
            return false;
        };
        *open(&self.reply) = Some(reply);
        true
    }
}

/// What [`ObSession::labels`] tells.
#[derive(Clone, Copy)]
pub enum About {
    Label(Layout),
    /// The Bangla a phonetic key would produce next.
    Hint,
    /// What a held key offers, with spaces between.
    Conjuncts(Layout),
    /// How unlikely the key is to come next, as a number.
    Unlikely,
}

pub struct ObSession {
    session: Session,
    generation: u32,
    last: Vec<u8>,
    worker: Arc<Worker>,
}

impl ObSession {
    pub fn new() -> Self {
        ObSession {
            session: Session::new(),
            generation: 0,
            last: Vec::with_capacity(1024),
            worker: Arc::default(),
        }
    }

    /// `None` if the event makes no sense. The session is then unchanged.
    pub fn event(&mut self, kind: u32, arg: u32, text: &[u8]) -> Option<&[u8]> {
        let event = match kind {
            // What the worker found.
            11 => Event::Suggested(open(&self.worker.reply).take()?),
            _ => decode(kind, arg, text)?,
        };
        let result = catch_unwind(AssertUnwindSafe(|| self.session.apply(event)));
        let Ok(mut out) = result else {
            let layout = self.session.layout();
            self.session = Session::new();
            self.session.apply(Event::Layout(layout));
            return None;
        };
        self.generation = self.generation.wrapping_add(1);
        let work = !out.jobs.is_empty();
        open(&self.worker.jobs).append(&mut out.jobs);
        encode(
            &out,
            work,
            self.generation,
            self.session.wants_capital(),
            &mut self.last,
        )?;
        Some(&self.last)
    }

    /// Something about each key in `keys`, as u8 length + UTF-8.
    pub fn labels(&self, what: About, keys: &[u8]) -> Vec<u8> {
        let mut out = Vec::with_capacity(keys.len() * 8);
        for &k in keys {
            let k = k as char;
            let s = match what {
                About::Label(l) => self.session.label(l, k).to_string(),
                About::Hint => self.session.hint(k),
                About::Conjuncts(l) => self.session.conjuncts(l, k),
                About::Unlikely => self
                    .session
                    .unlikely(k)
                    .map_or(String::new(), |n| n.to_string()),
            };
            out.push(s.len() as u8);
            out.extend_from_slice(s.as_bytes());
        }
        out
    }
}

impl Default for ObSession {
    fn default() -> Self {
        Self::new()
    }
}

fn layout(v: u32) -> Option<Layout> {
    Some(match v {
        0 => Layout::Phonetic,
        1 => Layout::Probhat,
        2 => Layout::English,
        3 => Layout::Number,
        _ => return None,
    })
}

fn decode(kind: u32, arg: u32, text: &[u8]) -> Option<Event> {
    // The left edge of `before` may cut a character in half, so be lenient.
    let text = || String::from_utf8_lossy(text).into_owned();
    Some(match kind {
        0 => Event::Key(char::from_u32(arg).filter(|c| matches!(c, ' '..='~'))?),
        1 => Event::Text(text()),
        2 => Event::Space,
        3 => Event::Enter { newline: arg == 1 },
        4 => Event::Backspace {
            selection: arg == 1,
        },
        5 => Event::CursorMoved {
            before: text(),
            after: char::from_u32(arg).filter(|&c| c != '\0'),
        },
        6 => Event::Field {
            field: match arg & 0xff {
                0 => Field::Text,
                1 => Field::Email,
                2 => Field::Url,
                3 => Field::Password,
                4 => Field::Number,
                _ => return None,
            },
            private: arg & 0x100 != 0,
            capitals: match arg >> 9 {
                0 => Capitals::None,
                1 => Capitals::Sentences,
                2 => Capitals::Words,
                3 => Capitals::Letters,
                _ => return None,
            },
            before: text(),
        },
        7 => Event::Layout(layout(arg)?),
        8 => Event::Digits(match arg {
            0 => Digits::Auto,
            1 => Digits::Bangla,
            2 => Digits::English,
            _ => return None,
        }),
        9 => Event::Pick(arg),
        10 => Event::Assist(Assist {
            suggest: arg & 1 != 0,
            smart: arg & 2 != 0,
            learn: arg & 4 != 0,
        }),
        // 11 comes from the worker, see [`ObSession::event`].
        12 => Event::Heard {
            text: text(),
            done: arg == 1,
        },
        13 => Event::Restore,
        _ => return None,
    })
}

fn encode(o: &Output, work: bool, generation: u32, capital: bool, b: &mut Vec<u8>) -> Option<()> {
    b.clear();
    b.extend(generation.to_le_bytes());
    let flag = |on: bool, f: u8| if on { f } else { 0 };
    b.push(
        flag(o.finish, FLAG_FINISH)
            | flag(o.replace_selection, FLAG_REPLACE_SELECTION)
            | flag(o.delete_key, FLAG_DELETE_KEY)
            | flag(capital, FLAG_CAPITAL)
            | flag(o.next, FLAG_NEXT)
            | flag(work, FLAG_WORK),
    );
    b.push(o.layout as u8);
    b.extend((o.candidates.len() as u16).to_le_bytes());
    b.extend(o.delete.to_le_bytes());
    for s in [&o.commit, &o.composing].into_iter().chain(&o.candidates) {
        b.extend(u32::try_from(s.len()).ok()?.to_le_bytes());
        b.extend(s.as_bytes());
    }
    Some(())
}

/// Silences panic messages: they can quote the text being typed.
fn quiet_panics() {
    static ONCE: std::sync::Once = std::sync::Once::new();
    ONCE.call_once(|| std::panic::set_hook(Box::new(|_| {})));
}

/// Copies `src` to `out` if it fits. Always returns the size needed.
///
/// # Safety
/// `out` must point to `cap` writable bytes.
unsafe fn copy_out(src: &[u8], out: *mut u8, cap: usize) -> usize {
    if src.len() <= cap && !out.is_null() {
        std::ptr::copy_nonoverlapping(src.as_ptr(), out, src.len());
    }
    src.len()
}

/// # Safety
/// `p` must point to `len` readable bytes, or `len` must be 0.
unsafe fn bytes<'a>(p: *const u8, len: usize) -> &'a [u8] {
    if p.is_null() || len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(p, len)
    }
}

// ---- C interface, for Swift ----

#[no_mangle]
pub extern "C" fn ob_new() -> *mut ObSession {
    quiet_panics();
    Box::into_raw(Box::new(ObSession::new()))
}

/// # Safety
/// `s` must come from [`ob_new`] and not be used again.
#[no_mangle]
pub unsafe extern "C" fn ob_free(s: *mut ObSession) {
    if !s.is_null() {
        drop(Box::from_raw(s));
    }
}

/// Applies one event. Returns the size of the result, or 0 on failure. If that
/// is more than `cap`, nothing was written: fetch it with [`ob_last`].
///
/// # Safety
/// `s` from [`ob_new`], used by one thread at a time; buffers as large as stated.
#[no_mangle]
pub unsafe extern "C" fn ob_event(
    s: *mut ObSession,
    kind: u32,
    arg: u32,
    text: *const u8,
    len: usize,
    out: *mut u8,
    cap: usize,
) -> usize {
    let Some(s) = s.as_mut() else { return 0 };
    match s.event(kind, arg, bytes(text, len)) {
        Some(r) => copy_out(r, out, cap),
        None => 0,
    }
}

/// The last result again.
///
/// # Safety
/// As [`ob_event`].
#[no_mangle]
pub unsafe extern "C" fn ob_last(s: *const ObSession, out: *mut u8, cap: usize) -> usize {
    s.as_ref().map_or(0, |s| copy_out(&s.last, out, cap))
}

/// The half of `s` that works on another thread.
///
/// # Safety
/// `s` from [`ob_new`]. The result lives until the process ends.
#[no_mangle]
pub unsafe extern "C" fn ob_worker(s: *const ObSession) -> *const Worker {
    s.as_ref()
        .map_or(std::ptr::null(), |s| Arc::into_raw(s.worker.clone()))
}

/// Answers the last question. True if event 11 now has something to tell.
///
/// # Safety
/// `w` from [`ob_worker`]. Any thread.
#[no_mangle]
pub unsafe extern "C" fn ob_work(w: *const Worker) -> bool {
    w.as_ref().is_some_and(Worker::work)
}

/// Gives the engine a word file: 0 Bangla, 1 English. False if it is damaged.
///
/// # Safety
/// `data` stays readable, for `len` bytes, until the process ends.
#[no_mangle]
pub unsafe extern "C" fn ob_words(
    w: *const Worker,
    which: u32,
    data: *const u8,
    len: usize,
) -> bool {
    let Some(w) = w.as_ref() else { return false };
    let dict = Dict::new(bytes(data, len));
    let fine = dict.is_some();
    let mut e = open(&w.engine);
    if which == 0 {
        e.bangla = dict;
    } else {
        e.english = dict;
    }
    fine
}

/// Replaces what was learnt with what an earlier [`Worker`] saved. Empty bytes forget everything.
///
/// # Safety
/// `data` is readable for `len` bytes.
#[no_mangle]
pub unsafe extern "C" fn ob_learnt(w: *const Worker, data: *const u8, len: usize) {
    if let Some(w) = w.as_ref() {
        let user = catch_unwind(|| User::load(bytes(data, len))).unwrap_or_default();
        open(&w.engine).user = user;
    }
}

/// What was learnt, if that changed since the last call.
pub fn learnt(w: &Worker) -> Option<Vec<u8>> {
    let mut e = open(&w.engine);
    catch_unwind(AssertUnwindSafe(|| e.user.save()))
        .ok()
        .flatten()
}

/// What each key in `keys` shows in layout `which`, the conjuncts it offers if 64 is added,
/// its hint if `which` is 255, or how unlikely it is to come next if 254.
///
/// # Safety
/// As [`ob_event`].
#[no_mangle]
pub unsafe extern "C" fn ob_labels(
    s: *const ObSession,
    which: u32,
    keys: *const u8,
    len: usize,
    out: *mut u8,
    cap: usize,
) -> usize {
    let Some(s) = s.as_ref() else { return 0 };
    let what = match which {
        255 => About::Hint,
        254 => About::Unlikely,
        n => match (n & 0x40 != 0, layout(n & !0x40)) {
            (false, Some(l)) => About::Label(l),
            (true, Some(l)) => About::Conjuncts(l),
            _ => return 0,
        },
    };
    let r = catch_unwind(AssertUnwindSafe(|| s.labels(what, bytes(keys, len))));
    r.map_or(0, |r| copy_out(&r, out, cap))
}

/// The first group of faces made of signs, for [`emoji_lines`].
const FACES: u32 = 100;

/// Emoji as text, one a line: the emoji, then its skin tones, separated by spaces.
/// `query` empty: all of `group`, and from 100 on the faces made of signs, which have no
/// tones. Otherwise the best matches for the readings in `query`, one a line.
/// Needs no session, so it may run on any thread.
pub fn emoji_lines(group: u32, query: &str) -> String {
    let line = |e: &obboy_core::emoji::Emoji| format!("{} {}\n", e.emoji, e.tones);
    if query.is_empty() {
        if let Some(g) = group.checked_sub(FACES) {
            return obboy_core::faces::group(g as usize)
                .map(|f| format!("{f}\n"))
                .collect();
        }
        let g = u8::try_from(group).unwrap_or(u8::MAX);
        return obboy_core::emoji::group(g).map(line).collect();
    }
    let readings: Vec<&str> = query.lines().collect();
    obboy_core::emoji::search(&readings, 48)
        .into_iter()
        .map(line)
        .collect()
}

/// [`emoji_lines`] into `out`. Returns the size needed, which may be more than `cap`.
///
/// # Safety
/// `query` is readable for `len` bytes and `out` is writable for `cap` bytes.
#[no_mangle]
pub unsafe extern "C" fn ob_emoji(
    group: u32,
    query: *const u8,
    len: usize,
    out: *mut u8,
    cap: usize,
) -> usize {
    let query = if len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(query, len)
    };
    let Ok(query) = std::str::from_utf8(query) else {
        return 0;
    };
    let text = catch_unwind(|| emoji_lines(group, query)).unwrap_or_default();
    if text.len() <= cap {
        std::ptr::copy_nonoverlapping(text.as_ptr(), out, text.len());
    }
    text.len()
}

/// How many UTF-16 units the cursor moves to pass one letter: forward over the start of
/// `text` if `how` is 0, back over its end if 1. From 2 on, back over `how - 1` words.
///
/// # Safety
/// `text` is readable for `len` bytes.
#[no_mangle]
pub unsafe extern "C" fn ob_step(text: *const u8, len: usize, how: u32) -> usize {
    if len == 0 {
        return 0;
    }
    let text = String::from_utf8_lossy(std::slice::from_raw_parts(text, len));
    catch_unwind(|| match how {
        0 => obboy_core::cursor::step_forward(&text),
        1 => obboy_core::cursor::step_back(&text),
        n => obboy_core::cursor::words_back(&text, n as usize - 1),
    })
    .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn result_bytes() {
        let mut s = ObSession::new();
        let r = s.event(0, 'k' as u32, &[]).unwrap();
        assert_eq!(r[..12], [1, 0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0]);
        assert_eq!(
            r[12..],
            [
                &[0, 0, 0, 0, 3, 0, 0, 0][..],
                "ক".as_bytes(),
                &[3, 0, 0, 0],
                "ক".as_bytes(),
                &[1, 0, 0, 0],
                b"k"
            ]
            .concat()
        );
    }

    #[test]
    fn a_small_buffer_loses_nothing() {
        unsafe {
            let s = ob_new();
            let mut b = [0u8; 64];
            let need = ob_event(s, 0, 'k' as u32, std::ptr::null(), 0, b.as_mut_ptr(), 4);
            assert!(need > 4 && b == [0; 64]);
            assert_eq!(ob_last(s, b.as_mut_ptr(), 64), need);
            assert_eq!(&b[20..23], "ক".as_bytes());
            ob_free(s);
        }
    }

    #[test]
    fn long_speech_comes_back_whole() {
        let mut s = ObSession::new();
        let said = "কথা ".repeat(20_000);
        let said = said.trim_end();
        for done in [0, 1] {
            let r = s.event(12, done, said.as_bytes()).expect("lost");
            let found = r.windows(said.len()).any(|w| w == said.as_bytes());
            assert!(found, "done: {done}");
        }
    }

    #[test]
    fn nonsense_is_refused() {
        let mut s = ObSession::new();
        for (k, a) in [(99, 0), (0, 0x995), (0, 10), (7, 9), (6, 9), (8, 5)] {
            assert!(s.event(k, a, &[]).is_none(), "{k} {a}");
        }
    }

    #[test]
    fn labels_come_from_the_core() {
        let s = ObSession::new();
        assert_eq!(
            s.labels(About::Label(Layout::Probhat), b"k"),
            [&[3][..], "ক".as_bytes()].concat()
        );
        assert_eq!(
            s.labels(About::Hint, b"k1"),
            [&[3][..], "ক".as_bytes(), &[0]].concat()
        );
    }

    #[test]
    fn suggestions_go_round_by_the_other_thread() {
        let words = concat!(
            env!("CARGO_MANIFEST_DIR"),
            "/../../android/app/src/main/assets/bn.dict"
        );
        let words: &'static [u8] = std::fs::read(words).unwrap().leak();
        let mut s = ObSession::new();
        unsafe {
            let w = ob_worker(&s);
            assert!(!ob_words(w, 0, words.as_ptr(), 100));
            assert!(ob_words(w, 0, words.as_ptr(), words.len()));
            assert!(!ob_work(w), "nothing to do yet");
            assert!(s.event(11, 0, &[]).is_none(), "nothing to tell yet");
            s.event(10, 7, &[]).unwrap();
            for k in "amra".chars() {
                assert_ne!(s.event(0, k as u32, &[]).unwrap()[4] & FLAG_WORK, 0);
            }
            assert!(ob_work(w));
            let r = String::from_utf8_lossy(s.event(11, 0, &[]).unwrap()).into_owned();
            assert!(r.contains("আমরা"));
            assert!(learnt(&*w).is_none());
            s.event(2, 0, &[]).unwrap();
            ob_work(w);
            let kept = learnt(&*w).unwrap();
            ob_learnt(w, kept.as_ptr(), kept.len());
            assert!(!open(&(*w).engine).user.is_empty());
            ob_learnt(w, std::ptr::null(), 0);
            assert!(open(&(*w).engine).user.is_empty());
        }
    }

    #[test]
    fn emoji_by_group_and_by_name() {
        assert!(emoji_lines(1, "").contains("👍 👍🏻 👍🏼"));
        assert!(emoji_lines(0, "হাসি\nlaugh").contains("😂"));
        assert!(emoji_lines(100, "").starts_with(":-)\n;-)\n"));
        assert_eq!(emoji_lines(99, ""), "");
        assert_eq!(emoji_lines(300, ""), "");
        let mut small = [0u8; 4];
        let need = unsafe { ob_emoji(0, std::ptr::null(), 0, small.as_mut_ptr(), 4) };
        assert!(need > 4);
        assert_eq!(small, [0; 4]);
    }

    #[test]
    fn steps_over_whole_letters() {
        let t = "আমক্ষা";
        unsafe {
            assert_eq!(ob_step(t.as_ptr(), t.len(), 1), 4);
            assert_eq!(ob_step(t.as_ptr(), t.len(), 0), 1);
            assert_eq!(ob_step(std::ptr::null(), 0, 1), 0);
        }
    }
}
