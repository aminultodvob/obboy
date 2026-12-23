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
//! u16 length + UTF-8   commit
//! u16 length + UTF-8   composing
//! u16 length + UTF-8   each candidate
//! ```

use obboy_core::{Digits, Event, Field, Layout, Output, Session};
use std::panic::{catch_unwind, AssertUnwindSafe};

pub mod jni;

pub const FLAG_FINISH: u8 = 1;
pub const FLAG_REPLACE_SELECTION: u8 = 2;
pub const FLAG_DELETE_KEY: u8 = 4;
pub const FLAG_CAPITAL: u8 = 8;

pub struct ObSession {
    session: Session,
    generation: u32,
    last: Vec<u8>,
}

impl ObSession {
    pub fn new() -> Self {
        ObSession {
            session: Session::new(),
            generation: 0,
            last: Vec::with_capacity(1024),
        }
    }

    /// `None` if the event makes no sense. The session is then unchanged.
    pub fn event(&mut self, kind: u32, arg: u32, text: &[u8]) -> Option<&[u8]> {
        let event = decode(kind, arg, text)?;
        let result = catch_unwind(AssertUnwindSafe(|| self.session.apply(event)));
        let Ok(out) = result else {
            let layout = self.session.layout();
            self.session = Session::new();
            self.session.apply(Event::Layout(layout));
            return None;
        };
        self.generation = self.generation.wrapping_add(1);
        encode(
            &out,
            self.generation,
            self.session.wants_capital(),
            &mut self.last,
        )?;
        Some(&self.last)
    }

    /// Labels (`hints` false) or phonetic hints (true) for each key in `keys`,
    /// each as u8 length + UTF-8.
    pub fn labels(&self, layout: Option<Layout>, keys: &[u8]) -> Vec<u8> {
        let mut out = Vec::with_capacity(keys.len() * 8);
        for &k in keys {
            let s = match layout {
                Some(l) => self.session.label(l, k as char).to_string(),
                None => self.session.hint(k as char),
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
        5 => Event::CursorMoved { before: text() },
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
        _ => return None,
    })
}

fn encode(o: &Output, generation: u32, capital: bool, b: &mut Vec<u8>) -> Option<()> {
    b.clear();
    b.extend(generation.to_le_bytes());
    let flag = |on: bool, f: u8| if on { f } else { 0 };
    b.push(
        flag(o.finish, FLAG_FINISH)
            | flag(o.replace_selection, FLAG_REPLACE_SELECTION)
            | flag(o.delete_key, FLAG_DELETE_KEY)
            | flag(capital, FLAG_CAPITAL),
    );
    b.push(o.layout as u8);
    b.extend((o.candidates.len() as u16).to_le_bytes());
    b.extend(o.delete.to_le_bytes());
    for s in [&o.commit, &o.composing].into_iter().chain(&o.candidates) {
        b.extend(u16::try_from(s.len()).ok()?.to_le_bytes());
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

/// What each key in `keys` shows in `layout`, or its hint if `layout` is 255.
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
    let which = match which {
        255 => None,
        l => match layout(l) {
            Some(l) => Some(l),
            None => return 0,
        },
    };
    let r = catch_unwind(AssertUnwindSafe(|| s.labels(which, bytes(keys, len))));
    r.map_or(0, |r| copy_out(&r, out, cap))
}

/// Emoji as text, one a line: the emoji, then its skin tones, separated by spaces.
/// `query` empty: all of `group`. Otherwise the best matches for the readings in
/// `query`, one a line. Needs no session, so it may run on any thread.
pub fn emoji_lines(group: u32, query: &str) -> String {
    let line = |e: &obboy_core::emoji::Emoji| format!("{} {}\n", e.emoji, e.tones);
    if query.is_empty() {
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

/// How many UTF-16 units the cursor moves to pass one letter: back over the end
/// of `text`, or forward over its start.
///
/// # Safety
/// `text` is readable for `len` bytes.
#[no_mangle]
pub unsafe extern "C" fn ob_step(text: *const u8, len: usize, back: bool) -> usize {
    if len == 0 {
        return 0;
    }
    let text = String::from_utf8_lossy(std::slice::from_raw_parts(text, len));
    catch_unwind(|| {
        if back {
            obboy_core::cursor::step_back(&text)
        } else {
            obboy_core::cursor::step_forward(&text)
        }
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
                &[0, 0, 3, 0][..],
                "ক".as_bytes(),
                &[3, 0],
                "ক".as_bytes(),
                &[1, 0],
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
            assert_eq!(&b[16..19], "ক".as_bytes());
            ob_free(s);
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
            s.labels(Some(Layout::Probhat), b"k"),
            [&[3][..], "ক".as_bytes()].concat()
        );
        assert_eq!(
            s.labels(None, b"k1"),
            [&[3][..], "ক".as_bytes(), &[0]].concat()
        );
    }

    #[test]
    fn emoji_by_group_and_by_name() {
        assert!(emoji_lines(1, "").contains("👍 👍🏻 👍🏼"));
        assert!(emoji_lines(0, "হাসি\nlaugh").contains("😂"));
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
            assert_eq!(ob_step(t.as_ptr(), t.len(), true), 4);
            assert_eq!(ob_step(t.as_ptr(), t.len(), false), 1);
            assert_eq!(ob_step(std::ptr::null(), 0, true), 0);
        }
    }
}
