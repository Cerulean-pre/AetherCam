use std::sync::OnceLock;

use crate::lut::Lut3D;

const PRESET_LUT_SIZE: usize = 17;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[repr(i32)]
pub enum ColorPreset {
    Natural = 0,
    WarmFilm = 1,
    CleanNeutral = 2,
}

impl ColorPreset {
    pub fn from_id(id: i32) -> Self {
        match id {
            1 => Self::WarmFilm,
            2 => Self::CleanNeutral,
            _ => Self::Natural,
        }
    }
}

struct ToneParams {
    knee: f32,
    shoulder_strength: f32,
    shadow_lift: f32,
    saturation: f32,
    high_sat_rolloff: f32,
    contrast: f32,
    mid_tint: [f32; 3],
    shadow_tint: [f32; 3],
}

pub fn get_preset_lut(preset: ColorPreset) -> &'static Lut3D {
    static NATURAL_LUT: OnceLock<Lut3D> = OnceLock::new();
    static WARM_FILM_LUT: OnceLock<Lut3D> = OnceLock::new();
    static CLEAN_NEUTRAL_LUT: OnceLock<Lut3D> = OnceLock::new();

    match preset {
        ColorPreset::Natural => NATURAL_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.62,
                shoulder_strength: 0.55,
                shadow_lift: 0.014,
                saturation: 0.94,
                high_sat_rolloff: 0.16,
                contrast: 1.03,
                mid_tint: [0.009, 0.002, -0.009],
                shadow_tint: [0.0, 0.0, 0.0],
            })
        }),
        ColorPreset::WarmFilm => WARM_FILM_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.56,
                shoulder_strength: 0.72,
                shadow_lift: 0.028,
                saturation: 0.90,
                high_sat_rolloff: 0.22,
                contrast: 0.98,
                mid_tint: [0.022, 0.007, -0.020],
                shadow_tint: [-0.004, 0.002, 0.008],
            })
        }),
        ColorPreset::CleanNeutral => CLEAN_NEUTRAL_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.68,
                shoulder_strength: 0.42,
                shadow_lift: 0.008,
                saturation: 0.97,
                high_sat_rolloff: 0.10,
                contrast: 1.01,
                mid_tint: [0.0, 0.0, 0.0],
                shadow_tint: [0.0, 0.0, 0.0],
            })
        }),
    }
}

fn build_preset_lut(params: ToneParams) -> Lut3D {
    Lut3D::from_fn(PRESET_LUT_SIZE, |srgb| apply_tone_curve(srgb, &params))
}

fn apply_tone_curve(srgb: [f32; 3], params: &ToneParams) -> [f32; 3] {
    let mut lin = [
        srgb_to_linear(srgb[0]),
        srgb_to_linear(srgb[1]),
        srgb_to_linear(srgb[2]),
    ];

    let luma = luminance(lin);
    if luma > params.knee && luma > 0.0 {
        let headroom = (1.0 - params.knee).max(0.001);
        let excess = luma - params.knee;
        let compressed =
            params.knee + excess / (1.0 + params.shoulder_strength * (excess / headroom));
        let scale = (compressed / luma).min(1.0);
        lin[0] *= scale;
        lin[1] *= scale;
        lin[2] *= scale;
    }

    let mut graded = [
        linear_to_srgb(lin[0]),
        linear_to_srgb(lin[1]),
        linear_to_srgb(lin[2]),
    ];

    for ch in &mut graded {
        let lifted = *ch + params.shadow_lift * (1.0 - *ch) * (1.0 - *ch);
        let centered = lifted - 0.5;
        let contrasted = 0.5 + centered * params.contrast;
        *ch = contrasted.clamp(0.0, 1.0);
    }

    let srgb_luma = luminance(graded);
    let max_c = graded[0].max(graded[1]).max(graded[2]);
    let min_c = graded[0].min(graded[1]).min(graded[2]);
    let chroma = max_c - min_c;
    let sat_factor = params.saturation * (1.0 - params.high_sat_rolloff * chroma * chroma);

    for ch in &mut graded {
        *ch = srgb_luma + (*ch - srgb_luma) * sat_factor;
    }

    let mid_weight = 4.0 * srgb_luma * (1.0 - srgb_luma);
    let shadow_weight = (1.0 - srgb_luma).powi(2);

    for i in 0..3 {
        graded[i] = (graded[i]
            + params.mid_tint[i] * mid_weight
            + params.shadow_tint[i] * shadow_weight)
            .clamp(0.0, 1.0);
    }

    graded
}

#[inline]
fn luminance(rgb: [f32; 3]) -> f32 {
    0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]
}

#[inline]
fn srgb_to_linear(c: f32) -> f32 {
    let c = c.clamp(0.0, 1.0);
    if c <= 0.04045 {
        c / 12.92
    } else {
        ((c + 0.055) / 1.055).powf(2.4)
    }
}

#[inline]
fn linear_to_srgb(c: f32) -> f32 {
    let c = c.clamp(0.0, 1.0);
    if c <= 0.0031308 {
        c * 12.92
    } else {
        1.055 * c.powf(1.0 / 2.4) - 0.055
    }
}
