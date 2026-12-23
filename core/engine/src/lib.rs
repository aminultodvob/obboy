//! All typing logic for Obboy. No UI, no network, no logging.
//!
//! [`Session`] is a state machine: one [`Event`] in, one [`Output`] out. The
//! same events always give the same outputs, so it is tested without a phone.

pub mod avro;
pub mod cursor;
pub mod emoji;
pub mod probhat;
mod session;

pub use session::{Digits, Event, Field, Layout, Output, Session};
