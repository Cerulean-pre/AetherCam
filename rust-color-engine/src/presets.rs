use std::sync::OnceLock;

use crate::lut::Lut3D;

const PRESET_LUT_SIZE: usize = 33;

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
    spec_desat_start: f32,
    spec_desat_amount: f32,
    shadow_lift: f32,
    midtone_lift: f32,
    saturation: f32,
    high_sat_rolloff: f32,
    contrast: f32,
    mid_tint: [f32; 3],
    shadow_tint: [f32; 3],
    selective_hsl: bool,
}

pub fn get_preset_lut(preset: ColorPreset) -> &'static Lut3D {
    static NATURAL_LUT: OnceLock<Lut3D> = OnceLock::new();
    static WARM_FILM_LUT: OnceLock<Lut3D> = OnceLock::new();
    static CLEAN_NEUTRAL_LUT: OnceLock<Lut3D> = OnceLock::new();

    match preset {
        ColorPreset::Natural => NATURAL_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.62,
                shoulder_strength: 0.52,
                spec_desat_start: 0.80,
                spec_desat_amount: 0.25,
                shadow_lift: 0.005,
                midtone_lift: 0.012,
                saturation: 1.02,
                high_sat_rolloff: 0.14,
                contrast: 1.03,
                mid_tint: [0.010, 0.003, -0.008],
                shadow_tint: [0.0, 0.0, 0.0],
                selective_hsl: true,
            })
        }),
        ColorPreset::WarmFilm => WARM_FILM_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.58,
                shoulder_strength: 0.65,
                spec_desat_start: 0.78,
                spec_desat_amount: 0.24,
                shadow_lift: 0.028,
                midtone_lift: 0.022,
                saturation: 0.98,
                high_sat_rolloff: 0.18,
                contrast: 0.97,
                mid_tint: [0.020, 0.007, -0.018],
                shadow_tint: [-0.003, 0.002, 0.007],
                selective_hsl: true,
            })
        }),
        ColorPreset::CleanNeutral => CLEAN_NEUTRAL_LUT.get_or_init(|| {
            build_preset_lut(ToneParams {
                knee: 0.68,
                shoulder_strength: 0.42,
                spec_desat_start: 0.84,
                spec_desat_amount: 0.20,
                shadow_lift: 0.012,
                midtone_lift: 0.008,
                saturation: 0.99,
                high_sat_rolloff: 0.10,
                contrast: 1.00,
                mid_tint: [0.0, 0.0, 0.0],
                shadow_tint: [0.0, 0.0, 0.0],
                selective_hsl: false,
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

    let post_luma = luminance(lin);
    if post_luma > params.spec_desat_start {
        let t = ((post_luma - params.spec_desat_start) / (1.0 - params.spec_desat_start))
            .clamp(0.0, 1.0);
        let desat = t * t * params.spec_desat_amount;
        for ch in &mut lin {
            *ch = *ch + (post_luma - *ch) * desat;
        }
    }

    let mut graded = [
        linear_to_srgb(lin[0]),
        linear_to_srgb(lin[1]),
        linear_to_srgb(lin[2]),
    ];

    for ch in &mut graded {
        let v = *ch;
        let lifted = v
            + params.shadow_lift * (1.0 - v) * (1.0 - v)
            + params.midtone_lift * 4.0 * v * (1.0 - v);
        let centered = lifted - 0.5;
        let contrasted = 0.5 + centered * params.contrast;
        *ch = contrasted.clamp(0.0, 1.0);
    }

    if params.selective_hsl {
        graded = apply_selective_hsl(graded);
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

fn apply_selective_hsl(rgb: [f32; 3]) -> [f32; 3] {
    let (mut h, mut s, mut l) = rgb_to_hsl(rgb);
    if s < 0.01 {
        return rgb;
    }

    let sat_mask = (s / 0.15).clamp(0.0, 1.0);
    let mid_bell = (4.0 * l * (1.0 - l)).clamp(0.0, 1.0);

    let skin_w = hue_weight(h, 26.0, 16.0) * sat_mask;
    let yellow_w = hue_weight(h, 58.0, 15.0) * sat_mask;
    let green_w = hue_weight(h, 118.0, 32.0) * sat_mask;
    let sky_w = hue_weight(h, 215.0, 22.0) * sat_mask;
    let red_w = hue_weight(h, 0.0, 16.0) * sat_mask;

    h += -1.5 * skin_w;
    h += 4.5 * green_w;
    h += -1.5 * sky_w;
    h = h.rem_euclid(360.0);

    let sat_mult = 1.0
        + (-0.02) * skin_w
        + (-0.06) * yellow_w
        + (-0.08) * green_w
        + (-0.02) * sky_w
        + (-0.04) * red_w;
    s = (s * sat_mult).clamp(0.0, 1.0);

    l += 0.016 * skin_w * mid_bell;
    l = l.clamp(0.0, 1.0);

    hsl_to_rgb(h, s, l)
}

#[inline]
fn hue_weight(h: f32, center: f32, sigma: f32) -> f32 {
    let mut d = (h - center).abs();
    if d > 180.0 {
        d = 360.0 - d;
    }
    let x = d / sigma;
    (-0.5 * x * x).exp()
}

fn rgb_to_hsl(rgb: [f32; 3]) -> (f32, f32, f32) {
    let r = rgb[0];
    let g = rgb[1];
    let b = rgb[2];
    let max = r.max(g).max(b);
    let min = r.min(g).min(b);
    let l = 0.5 * (max + min);
    let d = max - min;

    if d < 1e-6 {
        return (0.0, 0.0, l);
    }

    let s = if l > 0.5 {
        d / (2.0 - max - min)
    } else {
        d / (max + min)
    };

    let h = if (max - r).abs() < 1e-6 {
        60.0 * (((g - b) / d).rem_euclid(6.0))
    } else if (max - g).abs() < 1e-6 {
        60.0 * ((b - r) / d + 2.0)
    } else {
        60.0 * ((r - g) / d + 4.0)
    };

    (h, s.clamp(0.0, 1.0), l.clamp(0.0, 1.0))
}

fn hsl_to_rgb(h: f32, s: f32, l: f32) -> [f32; 3] {
    if s < 1e-6 {
        return [l, l, l];
    }

    let c = (1.0 - (2.0 * l - 1.0).abs()) * s;
    let h_prime = h.rem_euclid(360.0) / 60.0;
    let x = c * (1.0 - ((h_prime % 2.0) - 1.0).abs());
    let (r1, g1, b1) = if h_prime < 1.0 {
        (c, x, 0.0)
    } else if h_prime < 2.0 {
        (x, c, 0.0)
    } else if h_prime < 3.0 {
        (0.0, c, x)
    } else if h_prime < 4.0 {
        (0.0, x, c)
    } else if h_prime < 5.0 {
        (x, 0.0, c)
    } else {
        (c, 0.0, x)
    };
    let m = l - 0.5 * c;
    [
        (r1 + m).clamp(0.0, 1.0),
        (g1 + m).clamp(0.0, 1.0),
        (b1 + m).clamp(0.0, 1.0),
    ]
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
