use std::cell::RefCell;
struct S{i:[u8;256],o:String,p:okkhor::parser::Parser}
thread_local!{static T:RefCell<S>=RefCell::new(S{i:[0;256],o:String::new(),p:okkhor::parser::Parser::new_phonetic()});}
#[no_mangle] pub extern "C" fn inp()->*const u8{T.with(|t|t.borrow().i.as_ptr())}
#[no_mangle] pub extern "C" fn out()->*const u8{T.with(|t|t.borrow().o.as_ptr())}
#[no_mangle] pub extern "C" fn conv(n:usize)->usize{T.with(|t|{let s=&mut *t.borrow_mut();s.o.clear();if let Ok(x)=std::str::from_utf8(&s.i[..n.min(256)]){s.p.convert_into(x,&mut s.o);}s.o.len()})}
