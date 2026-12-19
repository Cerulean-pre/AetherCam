use std::fs::File;
use std::io::BufWriter;
use std::path::Path;
use std::time::Instant;

use image::codecs::jpeg::JpegEncoder;
use image::{DynamicImage, ExtendedColorType};
use rayon::prelude::*;

use crate::lut::Lut3D;
use crate::presets::{get_preset_lut, ColorPreset};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[repr(i32)]
pub enum AspectRatio {
    Ratio4x3 = 0,
    Square1x1 = 1,
    Ratio16x9 = 2,
    Full = 3,
}

impl AspectRatio {
    pub fn from_id(id: i32) -> Self {
        match id {
            1 => Self::Square1x1,
            2 => Self::Ratio16x9,
            3 => Self::Full,
            _ => Self::Ratio4x3,
        }
    }

    fn ratio_for_orientation(self, is_portrait: bool) -> f32 {
        match (self, is_portrait) {
            (Self::Ratio4x3, true) => 3.0 / 4.0,
            (Self::Ratio4x3, false) => 4.0 / 3.0,
            (Self::Square1x1, _) => 1.0,
            (Self::Ratio16x9, true) => 9.0 / 16.0,
            (Self::Ratio16x9, false) => 16.0 / 9.0,
            (Self::Full, true) => 9.0 / 20.0,
            (Self::Full, false) => 20.0 / 9.0,
        }
    }
}

#[derive(Debug, Clone, Copy)]
pub struct ProcessConfig {
    pub preset: ColorPreset,
    pub strength: f32,
    pub rotation_degrees: i32,
    pub aspect_ratio: AspectRatio,
    pub jpeg_quality: u8,
}

impl Default for ProcessConfig {
    fn default() -> Self {
        Self {
            preset: ColorPreset::Natural,
            strength: 1.0,
            rotation_degrees: 0,
            aspect_ratio: AspectRatio::Ratio4x3,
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

pub fn crop_to_aspect(img: DynamicImage, aspect: AspectRatio) -> DynamicImage {
    let w = img.width();
    let h = img.height();
    if w == 0 || h == 0 {
        return img;
    }

    let is_portrait = h > w;
    let target_ratio = aspect.ratio_for_orientation(is_portrait);
    let current_ratio = w as f32 / h as f32;

    if (current_ratio - target_ratio).abs() < 0.01 {
        return img;
    }

    let (crop_w, crop_h) = if current_ratio > target_ratio {
        let cw = ((h as f32 * target_ratio).round() as u32).clamp(1, w);
        (cw, h)
    } else {
        let ch = ((w as f32 / target_ratio).round() as u32).clamp(1, h);
        (w, ch)
    };

    let x = (w - crop_w) / 2;
    let y = (h - crop_h) / 2;
    img.crop_imm(x, y, crop_w, crop_h)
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
        config.aspect_ratio,
        config.jpeg_quality,
    )
}

pub fn process_image_file_with_lut(
    input_path: &Path,
    output_path: &Path,
    lut: &Lut3D,
    strength: f32,
    rotation_degrees: i32,
    aspect_ratio: AspectRatio,
    jpeg_quality: u8,
) -> Result<ProcessMetrics, String> {
    let total_start = Instant::now();

    let decode_start = Instant::now();
    let decoded = image::open(input_path)
        .map_err(|e| format!("Failed to decode input image {:?}: {}", input_path, e))?;
    let oriented = apply_orientation(decoded, rotation_degrees);
    let cropped = crop_to_aspect(oriented, aspect_ratio);
    let mut rgb = cropped.to_rgb8();
    let decode_ms = decode_start.elapsed().as_millis() as u64;

    let width = rgb.width();
    let height = rgb.height();

    let grade_start = Instant::now();
    if strength > 0.0 {
        crate::enhance::enhance_rgb_buffer(rgb.as_mut(), width as usize, height as usize);
    }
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
