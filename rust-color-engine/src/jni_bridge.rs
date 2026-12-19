use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;

use jni::objects::{JClass, JString};
use jni::sys::{jfloat, jint, jlong, jstring};
use jni::JNIEnv;

use crate::pipeline::{process_image_file, AspectRatio, ProcessConfig};
use crate::presets::ColorPreset;

#[no_mangle]
pub extern "system" fn Java_com_aethercam_app_NativeColorEngine_engineVersion<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    match env.new_string(concat!("aether-color-engine ", env!("CARGO_PKG_VERSION"))) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_aethercam_app_NativeColorEngine_processImage<'local>(
    env: JNIEnv<'local>,
    class: JClass<'local>,
    input_path: JString<'local>,
    output_path: JString<'local>,
    preset_id: jint,
    strength: jfloat,
    rotation_degrees: jint,
) -> jlong {
    Java_com_aethercam_app_NativeColorEngine_processImageWithAspect(
        env,
        class,
        input_path,
        output_path,
        preset_id,
        strength,
        rotation_degrees,
        AspectRatio::Ratio4x3 as jint,
    )
}

#[no_mangle]
pub extern "system" fn Java_com_aethercam_app_NativeColorEngine_processImageWithAspect<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_path: JString<'local>,
    output_path: JString<'local>,
    preset_id: jint,
    strength: jfloat,
    rotation_degrees: jint,
    aspect_ratio_id: jint,
) -> jlong {
    let input: String = match env.get_string(&input_path) {
        Ok(s) => s.into(),
        Err(_) => return -1,
    };
    let output: String = match env.get_string(&output_path) {
        Ok(s) => s.into(),
        Err(_) => return -1,
    };

    let effective_strength = if preset_id < 0 { 0.0 } else { strength };
    let config = ProcessConfig {
        preset: ColorPreset::from_id(preset_id),
        strength: effective_strength,
        rotation_degrees,
        aspect_ratio: AspectRatio::from_id(aspect_ratio_id),
        jpeg_quality: 94,
    };

    let result = catch_unwind(AssertUnwindSafe(|| {
        process_image_file(Path::new(&input), Path::new(&output), config)
    }));

    match result {
        Ok(Ok(metrics)) => metrics.total_ms as jlong,
        _ => -1,
    }
}
