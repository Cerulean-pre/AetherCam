use std::fs::File;
use std::io::BufWriter;
use std::path::Path;
use std::time::Instant;

use image::codecs::jpeg::JpegEncoder;
use image::imageops::FilterType;
use image::{DynamicImage, ExtendedColorType};
use rayon::prelude::*;

use crate::enhance::enhance_photo_rgb;
use crate::styles::{get_style_lut, PhotoStyle};

#[derive(Debug, Clone, Copy)]
pub struct EditParams {
    pub style_id: i32,
    pub intensity: f32,
    pub clarity: f32,
    pub light: f32,
    pub warmth: f32,
    pub hd_mode: bool,
    pub max_dimension: u32,
    pub rotation_degrees: i32,
    pub jpeg_quality: u8,
}

impl Default for EditParams {
    fn default() -> Self {
        Self {
            style_id: 0,
            intensity: 0.85,
            clarity: 0.45,
            light: 0.0,
            warmth: 0.0,
            hd_mode: false,
            max_dimension: 0,
            rotation_degrees: 0,
            jpeg_quality: 94,
        }
    }
}

#[derive(Debug, Clone, Copy)]
pub struct ProcessMetrics {
    pub width: u32,
    pub height: u32,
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

fn apply_resize_policy(img: DynamicImage, max_dimension: u32, hd_mode: bool) -> DynamicImage {
    let w = img.width();
    let h = img.height();
    let longest = w.max(h);
    if longest == 0 {
        return img;
    }

    if max_dimension > 0 {
        if longest > max_dimension {
            let scale = max_dimension as f32 / longest as f32;
            let nw = ((w as f32 * scale).round() as u32).max(1);
            let nh = ((h as f32 * scale).round() as u32).max(1);
            return img.resize_exact(nw, nh, FilterType::Triangle);
        }
        return img;
    }

    if hd_mode && longest < 1800 {
        let target_longest = ((longest as f32 * 1.5).round() as u32).min(2400);
        let scale = target_longest as f32 / longest as f32;
        let nw = ((w as f32 * scale).round() as u32).max(1);
        let nh = ((h as f32 * scale).round() as u32).max(1);
        return img.resize_exact(nw, nh, FilterType::CatmullRom);
    }

    img
}

pub fn process_photo_file(
    input_path: &Path,
    output_path: &Path,
    params: EditParams,
) -> Result<ProcessMetrics, String> {
    let started = Instant::now();

    let decoded = image::open(input_path)
        .map_err(|e| format!("Failed to open {:?}: {}", input_path, e))?;
    let oriented = apply_orientation(decoded, params.rotation_degrees);
    let resized = apply_resize_policy(oriented, params.max_dimension, params.hd_mode);
    let mut rgb = resized.to_rgb8();

    let width = rgb.width() as usize;
    let height = rgb.height() as usize;

    if params.clarity > 0.01 || params.hd_mode {
        enhance_photo_rgb(rgb.as_mut(), width, height, params.clarity, params.hd_mode);
    }

    let style_lut = PhotoStyle::from_id(params.style_id).map(get_style_lut);
    let blend = params.intensity.clamp(0.0, 1.0);
    let light = params.light.clamp(-1.0, 1.0);
    let warmth = params.warmth.clamp(-1.0, 1.0);

    let needs_pixel_pass =
        (style_lut.is_some() && blend > 0.0) || light.abs() > 0.005 || warmth.abs() > 0.005;

    if needs_pixel_pass {
        let gamma = (1.0 - light * 0.28).clamp(0.65, 1.45);
        let exposure_gain = 2.0_f32.powf(light * 0.35);
        let r_shift = warmth * 0.07;
        let b_shift = -warmth * 0.07;

        rgb.as_mut().par_chunks_mut(width * 3).for_each(|row| {
            for px in row.chunks_exact_mut(3) {
                let mut r = px[0] as f32 / 255.0;
                let mut g = px[1] as f32 / 255.0;
                let mut b = px[2] as f32 / 255.0;

                if light.abs() > 0.005 {
                    r = (r * exposure_gain).clamp(0.0, 1.0).powf(gamma);
                    g = (g * exposure_gain).clamp(0.0, 1.0).powf(gamma);
                    b = (b * exposure_gain).clamp(0.0, 1.0).powf(gamma);
                }

                if warmth.abs() > 0.005 {
                    let luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
                    let mid = 4.0 * luma * (1.0 - luma);
                    r = (r + r_shift * mid).clamp(0.0, 1.0);
                    b = (b + b_shift * mid).clamp(0.0, 1.0);
                }

                if let Some(lut) = style_lut {
                    if blend > 0.0 {
                        let styled = lut.sample_tetrahedral([r, g, b]);
                        r = r + (styled[0] - r) * blend;
                        g = g + (styled[1] - g) * blend;
                        b = b + (styled[2] - b) * blend;
                    }
                }

                px[0] = (r * 255.0).round().clamp(0.0, 255.0) as u8;
                px[1] = (g * 255.0).round().clamp(0.0, 255.0) as u8;
                px[2] = (b * 255.0).round().clamp(0.0, 255.0) as u8;
            }
        });
    }

    if let Some(parent) = output_path.parent() {
        if !parent.as_os_str().is_empty() {
            std::fs::create_dir_all(parent)
                .map_err(|e| format!("Failed to create dir {:?}: {}", parent, e))?;
        }
    }

    let out_file = File::create(output_path)
        .map_err(|e| format!("Failed to create {:?}: {}", output_path, e))?;
    let writer = BufWriter::new(out_file);
    let mut encoder = JpegEncoder::new_with_quality(writer, params.jpeg_quality.clamp(1, 100));
    encoder
        .encode(
            rgb.as_raw(),
            width as u32,
            height as u32,
            ExtendedColorType::Rgb8,
        )
        .map_err(|e| format!("Failed to encode {:?}: {}", output_path, e))?;

    Ok(ProcessMetrics {
        width: width as u32,
        height: height as u32,
        total_ms: started.elapsed().as_millis() as u64,
    })
}
