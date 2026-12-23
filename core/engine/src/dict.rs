//! The read-only word file: a tree of letters, laid out by `data/build_dict.py`.
//! Nothing is copied out of it; the phone maps it into memory and reads only what it needs.

const HEAD: usize = 20;
const NODE: usize = 8;

/// A place in the tree: the letters from the root to here.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Node {
    pub at: u32,
    pub letter: u8,
    /// The highest weight at or below this place.
    pub best: u8,
    /// The weight of the word that ends here, 0 if none does.
    pub own: u8,
    pub capitals: u8,
}

pub struct Dict {
    data: &'static [u8],
    nodes: usize,
    heads: usize,
    pairs: usize,
    /// The weight all words would have together.
    pub total: i32,
}

/// The byte that stands for `c` in the tree.
pub fn letter(c: char) -> Option<u8> {
    match c as u32 {
        0x200d => Some(1),
        n @ 0x980..=0x9ff => Some((n - 0x900) as u8),
        n @ 0x21..=0x7e => Some(n as u8),
        _ => None,
    }
}

pub fn character(b: u8) -> char {
    match b {
        1 => '\u{200d}',
        0x80.. => char::from_u32(b as u32 + 0x900).unwrap_or(' '),
        _ => b as char,
    }
}

impl Dict {
    /// None if the file is not one of ours or is cut short.
    pub fn new(data: &'static [u8]) -> Option<Dict> {
        if data.get(..4)? != b"OBD1" {
            return None;
        }
        let mut d = Dict {
            data,
            nodes: 0,
            heads: 0,
            pairs: 0,
            total: 0,
        };
        (d.nodes, d.heads, d.pairs, d.total) = (
            d.u32(4) as usize,
            d.u32(8) as usize,
            d.u32(12) as usize,
            d.u32(16) as i32,
        );
        let size = HEAD as u64 + (d.nodes as u64 + d.heads as u64) * 8 + d.pairs as u64 * 4;
        (d.nodes > 0 && size == data.len() as u64).then_some(d)
    }

    fn u32(&self, at: usize) -> u32 {
        match self.data.get(at..at + 4) {
            Some(b) => u32::from_le_bytes([b[0], b[1], b[2], b[3]]),
            None => 0,
        }
    }

    fn child(&self, at: usize) -> u32 {
        self.u32(HEAD + at * NODE)
    }

    pub fn node(&self, at: u32) -> Node {
        let i = HEAD + at as usize * NODE + 4;
        let b = self.data.get(i..i + 4).unwrap_or(&[0; 4]);
        Node {
            at,
            letter: b[0],
            best: b[1],
            own: b[2],
            capitals: b[3],
        }
    }

    pub fn children(&self, at: u32) -> impl Iterator<Item = Node> + '_ {
        let c = self.child(at as usize);
        let mut next = (c >> 30 & 1 == 0).then_some(c & 0x3fff_ffff);
        std::iter::from_fn(move || {
            let i = next?;
            next = (self.child(i as usize) >> 31 == 0 && (i as usize) + 1 < self.nodes)
                .then_some(i + 1);
            Some(self.node(i))
        })
    }

    pub fn find(&self, word: &str) -> Option<Node> {
        let mut n = self.node(0);
        for c in word.chars() {
            let l = letter(c)?;
            n = self.children(n.at).find(|k| k.letter == l)?;
        }
        (n.own > 0).then_some(n)
    }

    /// The word that ends at `at`.
    pub fn word(&self, mut at: u32) -> String {
        let mut w = Vec::new();
        while at > 0 && w.len() < 64 {
            w.push(character(self.node(at).letter));
            // The last place whose children start at or before this one.
            let (mut low, mut high) = (0, at);
            while high - low > 1 {
                let mid = (low + high) / 2;
                if self.child(mid as usize) & 0x3fff_ffff <= at {
                    low = mid;
                } else {
                    high = mid;
                }
            }
            at = low;
        }
        w.iter().rev().collect()
    }

    /// What often follows the word at `at`, most often first: place and weight.
    pub fn after(&self, at: u32) -> impl Iterator<Item = (u32, u8)> + '_ {
        let start = HEAD + self.nodes * NODE;
        let (mut low, mut high) = (0, self.heads);
        while low < high {
            let mid = (low + high) / 2;
            if self.u32(start + mid * 8) < at {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        let first = |i: usize| {
            if i < self.heads {
                self.u32(start + i * 8 + 4) as usize
            } else {
                self.pairs
            }
        };
        let here = low < self.heads && self.u32(start + low * 8) == at;
        let range = if here {
            first(low)..first(low + 1)
        } else {
            0..0
        };
        let tails = start + self.heads * 8;
        range.map(move |i| {
            let p = self.u32(tails + i * 4);
            (p & 0xff_ffff, (p >> 24) as u8)
        })
    }
}
