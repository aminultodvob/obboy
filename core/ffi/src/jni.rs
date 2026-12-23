//! Thin JNI. One direct ByteBuffer, owned by Kotlin, is shared by every call:
//! text is read from its start and results are written over it.

use crate::*;
use jni_sys::{jbyteArray, jclass, jint, jlong, jobject, JNIEnv};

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

/// Emoji lists are longer than the shared buffer and are fetched off the main
/// thread, so they travel in their own array.
///
/// # Safety
/// Called by the JVM. `query` is a byte array.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeEmoji(
    env: *mut JNIEnv,
    _: jclass,
    group: jint,
    query: jbyteArray,
) -> jbyteArray {
    let none = std::ptr::null_mut();
    let e = &**env;
    let (Some(length), Some(get), Some(new), Some(set)) = (
        e.GetArrayLength,
        e.GetByteArrayRegion,
        e.NewByteArray,
        e.SetByteArrayRegion,
    ) else {
        return none;
    };
    let mut q = vec![0u8; length(env, query) as usize];
    get(env, query, 0, q.len() as jint, q.as_mut_ptr().cast());
    let Ok(q) = String::from_utf8(q) else {
        return none;
    };
    let text = catch_unwind(|| emoji_lines(group as u32, &q)).unwrap_or_default();
    let out = new(env, text.len() as jint);
    if !out.is_null() {
        set(env, out, 0, text.len() as jint, text.as_ptr().cast());
    }
    out
}

/// # Safety
/// Called by the JVM. The first `len` bytes at `buf` are the text.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeStep(
    _: *mut JNIEnv,
    _: jclass,
    buf: jlong,
    len: jint,
    how: jint,
) -> jint {
    crate::ob_step(buf as *const u8, len.max(0) as usize, how as u32) as jint
}

/// # Safety
/// Called by the JVM. Main thread.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeWorker(
    _: *mut JNIEnv,
    _: jclass,
    s: jlong,
) -> jlong {
    ob_worker(s as *const ObSession) as jlong
}

/// # Safety
/// Called by the JVM. Any thread.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeWork(
    _: *mut JNIEnv,
    _: jclass,
    w: jlong,
) -> jint {
    ob_work(w as *const Worker) as jint
}

/// # Safety
/// Called by the JVM. The app keeps the file mapped for as long as it runs.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeWords(
    _: *mut JNIEnv,
    _: jclass,
    w: jlong,
    which: jint,
    data: jlong,
    len: jint,
) -> jint {
    ob_words(
        w as *const Worker,
        which as u32,
        data as *const u8,
        len.max(0) as usize,
    ) as jint
}

/// # Safety
/// Called by the JVM. `data` is a byte array.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeLearnt(
    env: *mut JNIEnv,
    _: jclass,
    w: jlong,
    data: jbyteArray,
) {
    let e = &**env;
    if let (Some(length), Some(get)) = (e.GetArrayLength, e.GetByteArrayRegion) {
        let mut b = vec![0u8; length(env, data) as usize];
        get(env, data, 0, b.len() as jint, b.as_mut_ptr().cast());
        ob_learnt(w as *const Worker, b.as_ptr(), b.len());
    }
}

/// # Safety
/// Called by the JVM. Null if nothing changed.
#[no_mangle]
pub unsafe extern "system" fn Java_com_obboy_keyboard_Core_nativeSave(
    env: *mut JNIEnv,
    _: jclass,
    w: jlong,
) -> jbyteArray {
    let none = std::ptr::null_mut();
    let e = &**env;
    let (Some(new), Some(set), Some(w)) = (
        e.NewByteArray,
        e.SetByteArrayRegion,
        (w as *const Worker).as_ref(),
    ) else {
        return none;
    };
    let Some(b) = learnt(w) else { return none };
    let out = new(env, b.len() as jint);
    if !out.is_null() {
        set(env, out, 0, b.len() as jint, b.as_ptr().cast());
    }
    out
}
