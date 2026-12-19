use std::fs::File;
use std::io::BufWriter;
use std::path::Path;
use std::time::Instant;

use image::codecs::jpeg::JpegEncoder;
use image::{DynamicImage, ExtendedColorType};
use rayon::prelude::*;

use crate::lut::Lut3D;
use crate::presets::{get_preset_lut, ColorPreset};

#[derive(Debug, Clone, Copy)]
pub struct ProcessConfig {
    pub preset: ColorPreset,
    pub strength: f32,
    pub rotation_degrees: i32,
    pub jpeg_quality: u8,
}

impl Default for ProcessConfig {
    fn default() -> Self {
        Self {
            preset: ColorPreset::Natural,
            strength: 1.0,
            rotation_degrees: 0,
            jpeg_quality: 94,
        }
    }
}

#[derive(Debug, Clone, Copy)]
pub struct ProcessMetrics {
    pub width: u32,
    pub height: u32,
    pub decode_ms: u64,
    pub grade_ms: u64,
    pub encode_ms: u64,
    pub total_ms: u64,
}

pub fn apply_orientation(img: DynamicImage, rotation_degrees: i32) -> DynamicImage {
    match rotation_degrees.rem_euclid(360) {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    }
}

pub fn process_rgb_buffer(pixels: &mut [u8], width: usize, lut: &Lut3D, strength: f32) {
    let blend = strength.clamp(0.0, 1.0);
    if blend <= 0.0 || width == 0 {
        return;
    }

    let row_bytes = width * 3;
    pixels.par_chunks_mut(row_bytes).for_each(|row| {
        for px in row.chunks_exact_mut(3) {
            let r = px[0] as f32 / 255.0;
            let g = px[1] as f32 / 255.0;
            let b = px[2] as f32 / 255.0;
            let graded = lut.sample_tetrahedral([r, g, b]);
            let out_r = r + (graded[0] - r) * blend;
            let out_g = g + (graded[1] - g) * blend;
            let out_b = b + (graded[2] - b) * blend;
            px[0] = (out_r * 255.0).round().clamp(0.0, 255.0) as u8;
            px[1] = (out_g * 255.0).round().clamp(0.0, 255.0) as u8;
            px[2] = (out_b * 255.0).round().clamp(0.0, 255.0) as u8;
        }
    });
}

pub fn process_image_file(
    input_path: &Path,
    output_path: &Path,
    config: ProcessConfig,
) -> Result<ProcessMetrics, String> {
    let lut = get_preset_lut(config.preset);
    process_image_file_with_lut(
        input_path,
        output_path,
        lut,
        config.strength,
        config.rotation_degrees,
        config.jpeg_quality,
    )
}

pub fn process_image_file_with_lut(
    input_path: &Path,
    output_path: &Path,
    lut: &Lut3D,
    strength: f32,
    rotation_degrees: i32,
    jpeg_quality: u8,
) -> Result<ProcessMetrics, String> {
    let total_start = Instant::now();

    let decode_start = Instant::now();
    let decoded = image::open(input_path)
        .map_err(|e| format!("Failed to decode input image {:?}: {}", input_path, e))?;
    let oriented = apply_orientation(decoded, rotation_degrees);
    let mut rgb = oriented.to_rgb8();
    let decode_ms = decode_start.elapsed().as_millis() as u64;

    let width = rgb.width();
    let height = rgb.height();

    let grade_start = Instant::now();
    process_rgb_buffer(rgb.as_mut(), width as usize, lut, strength);
    let grade_ms = grade_start.elapsed().as_millis() as u64;

    let encode_start = Instant::now();
    if let Some(parent) = output_path.parent() {
        if !parent.as_os_str().is_empty() {
            std::fs::create_dir_all(parent)
                .map_err(|e| format!("Failed to create output directory {:?}: {}", parent, e))?;
        }
    }
    let out_file = File::create(output_path)
        .map_err(|e| format!("Failed to create output file {:?}: {}", output_path, e))?;
    let writer = BufWriter::new(out_file);
    let mut encoder = JpegEncoder::new_with_quality(writer, jpeg_quality.clamp(1, 100));
    encoder
        .encode(rgb.as_raw(), width, height, ExtendedColorType::Rgb8)
        .map_err(|e| format!("Failed to encode output JPEG {:?}: {}", output_path, e))?;
    let encode_ms = encode_start.elapsed().as_millis() as u64;

    let total_ms = total_start.elapsed().as_millis() as u64;

    Ok(ProcessMetrics {
        width,
        height,
        decode_ms,
        grade_ms,
        encode_ms,
        total_ms,
    })
}
