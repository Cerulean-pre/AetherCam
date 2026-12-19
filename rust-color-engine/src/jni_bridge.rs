use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;

use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jfloat, jint, jlong, jstring, JNI_TRUE};
use jni::JNIEnv;

use crate::pipeline::{process_photo_file, EditParams};

#[no_mangle]
pub extern "system" fn Java_com_aethercam_app_NativePhotoEngine_engineVersion<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    match env.new_string(concat!("aether-photo-engine ", env!("CARGO_PKG_VERSION"))) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub extern "system" fn Java_com_aethercam_app_NativePhotoEngine_processPhoto<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_path: JString<'local>,
    output_path: JString<'local>,
    style_id: jint,
    intensity: jfloat,
    clarity: jfloat,
    light: jfloat,
    warmth: jfloat,
    hd_mode: jboolean,
    max_dimension: jint,
    rotation_degrees: jint,
) -> jlong {
    let input: String = match env.get_string(&input_path) {
        Ok(s) => s.into(),
        Err(_) => return -1,
    };
    let output: String = match env.get_string(&output_path) {
        Ok(s) => s.into(),
        Err(_) => return -1,
    };

    let params = EditParams {
        style_id,
        intensity,
        clarity,
        light,
        warmth,
        hd_mode: hd_mode == JNI_TRUE,
        max_dimension: max_dimension.max(0) as u32,
        rotation_degrees,
        jpeg_quality: if max_dimension > 0 { 88 } else { 94 },
    };

    let result = catch_unwind(AssertUnwindSafe(|| {
        process_photo_file(Path::new(&input), Path::new(&output), params)
    }));

    match result {
        Ok(Ok(metrics)) => metrics.total_ms as jlong,
        _ => -1,
    }
}
