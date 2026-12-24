//! All typing logic for Obboy. No UI, no network, no logging.
//!
//! [`Session`] is a state machine: one [`Event`] in, one [`Output`] out. The
//! same events always give the same outputs, so it is tested without a phone.

pub mod avro;
pub mod conjunct;
pub mod cursor;
pub mod dict;
pub mod emoji;
pub mod engine;
pub mod faces;
pub mod probhat;
mod session;
pub mod spell;
pub mod suggest;
pub mod touch;
pub mod user;

pub use engine::{Ask, Engine, Job, Reply};
pub use session::{Assist, Capitals, Digits, Event, Field, Layout, Output, Session};
