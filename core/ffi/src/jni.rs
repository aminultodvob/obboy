//! Thin JNI. One direct ByteBuffer, owned by Kotlin, is shared by every call:
//! text is read from its start and results are written over it.

use crate::*;
use jni_sys::{jclass, jint, jlong, jobject, JNIEnv};

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub extern "system" fn Java_com_obboy_keyboard_Core_nativeNew(_: *mut JNIEnv, _: jclass) -> jlong {
    ob_new() as jlong
}

/// The address of the shared buffer, read once.
///
/// # Safety
/// Called by the JVM with a direct ByteBuffer.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeAddress(
    env: *mut JNIEnv,
    _: jclass,
    buffer: jobject,
) -> jlong {
    match (**env).GetDirectBufferAddress {
        Some(f) => f(env, buffer) as jlong,
        None => 0,
    }
}

/// # Safety
/// Called by the JVM. `buf` holds `cap` bytes and `len` is within it.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeEvent(
    _: *mut JNIEnv,
    _: jclass,
    s: jlong,
    kind: jint,
    arg: jint,
    buf: jlong,
    len: jint,
    cap: jint,
) -> jint {
    let p = buf as *mut u8;
    ob_event(
        s as *mut ObSession,
        kind as u32,
        arg as u32,
        p,
        len as usize,
        p,
        cap as usize,
    ) as jint
}

/// # Safety
/// As `nativeEvent`.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeLabels(
    _: *mut JNIEnv,
    _: jclass,
    s: jlong,
    which: jint,
    buf: jlong,
    len: jint,
    cap: jint,
) -> jint {
    let p = buf as *mut u8;
    ob_labels(
        s as *const ObSession,
        which as u32,
        p,
        len as usize,
        p,
        cap as usize,
    ) as jint
}
