use jni::objects::JClass;
use jni::sys::jstring;
use jni::JNIEnv;

#[no_mangle]
pub extern "system" fn Java_com_protonholograms_natives_Native_version<'local>(env: JNIEnv<'local>, _class: JClass<'local>) -> jstring {
    match env.new_string(env!("CARGO_PKG_VERSION")) {
        Ok(text) => text.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}
