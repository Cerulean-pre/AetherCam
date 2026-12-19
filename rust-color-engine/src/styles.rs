use std::sync::OnceLock;

use crate::lut::Lut3D;

const STYLE_LUT_SIZE: usize = 33;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[repr(i32)]
pub enum PhotoStyle {
    Natural = 0,
    Glow = 1,
    Rich = 2,
    Cool = 3,
}

impl PhotoStyle {
    pub fn from_id(id: i32) -> Option<Self> {
        match id {
            0 => Some(Self::Natural),
            1 => Some(Self::Glow),
            2 => Some(Self::Rich),
            3 => Some(Self::Cool),
            _ => None,
        }
    }
}

struct StyleParams {
    knee: f32,
    shoulder_strength: f32,
    spec_desat_start: f32,
    spec_desat_amount: f32,
    shadow_lift: f32,
    midtone_lift: f32,
    contrast: f32,
    saturation: f32,
    high_sat_rolloff: f32,
    mid_tint: [f32; 3],
    shadow_tint: [f32; 3],
    selective_hsl: bool,
}

pub fn get_style_lut(style: PhotoStyle) -> &'static Lut3D {
    static NATURAL: OnceLock<Lut3D> = OnceLock::new();
    static GLOW: OnceLock<Lut3D> = OnceLock::new();
    static RICH: OnceLock<Lut3D> = OnceLock::new();
    static COOL: OnceLock<Lut3D> = OnceLock::new();

    match style {
        PhotoStyle::Natural => NATURAL.get_or_init(|| {
            Lut3D::from_fn(STYLE_LUT_SIZE, |rgb| {
                apply_style(
                    rgb,
                    &StyleParams {
                        knee: 0.62,
                        shoulder_strength: 0.52,
                        spec_desat_start: 0.80,
                        spec_desat_amount: 0.26,
                        shadow_lift: 0.005,
                        midtone_lift: 0.012,
                        contrast: 1.03,
                        saturation: 1.02,
                        high_sat_rolloff: 0.14,
                        mid_tint: [0.009, 0.003, -0.007],
                        shadow_tint: [0.0, 0.0, 0.0],
                        selective_hsl: true,
                    },
                )
            })
        }),
        PhotoStyle::Glow => GLOW.get_or_init(|| {
            Lut3D::from_fn(STYLE_LUT_SIZE, |rgb| {
                apply_style(
                    rgb,
                    &StyleParams {
                        knee: 0.58,
                        shoulder_strength: 0.64,
                        spec_desat_start: 0.76,
                        spec_desat_amount: 0.28,
                        shadow_lift: 0.016,
                        midtone_lift: 0.024,
                        contrast: 0.98,
                        saturation: 1.04,
                        high_sat_rolloff: 0.16,
                        mid_tint: [0.018, 0.006, -0.014],
                        shadow_tint: [0.002, 0.001, -0.002],
                        selective_hsl: true,
                    },
                )
            })
        }),
        PhotoStyle::Rich => RICH.get_or_init(|| {
            Lut3D::from_fn(STYLE_LUT_SIZE, |rgb| {
                apply_style(
                    rgb,
                    &StyleParams {
                        knee: 0.64,
                        shoulder_strength: 0.48,
                        spec_desat_start: 0.82,
                        spec_desat_amount: 0.22,
                        shadow_lift: 0.002,
                        midtone_lift: 0.004,
                        contrast: 1.07,
                        saturation: 1.05,
                        high_sat_rolloff: 0.16,
                        mid_tint: [0.006, 0.002, -0.005],
                        shadow_tint: [-0.002, 0.0, 0.003],
                        selective_hsl: true,
                    },
                )
            })
        }),
        PhotoStyle::Cool => COOL.get_or_init(|| {
            Lut3D::from_fn(STYLE_LUT_SIZE, |rgb| {
                apply_style(
                    rgb,
                    &StyleParams {
                        knee: 0.64,
                        shoulder_strength: 0.50,
                        spec_desat_start: 0.82,
                        spec_desat_amount: 0.24,
                        shadow_lift: 0.006,
                        midtone_lift: 0.010,
                        contrast: 1.02,
                        saturation: 0.98,
                        high_sat_rolloff: 0.12,
                        mid_tint: [-0.006, 0.001, 0.009],
                        shadow_tint: [-0.003, 0.001, 0.005],
                        selective_hsl: true,
                    },
                )
            })
        }),
    }
}

fn apply_style(srgb: [f32; 3], p: &StyleParams) -> [f32; 3] {
    let mut lin = [
        srgb_to_linear(srgb[0]),
        srgb_to_linear(srgb[1]),
        srgb_to_linear(srgb[2]),
    ];

    let luma = luminance(lin);
    if luma > p.knee && luma > 0.0 {
        let headroom = (1.0 - p.knee).max(0.001);
        let excess = luma - p.knee;
        let compressed = p.knee + excess / (1.0 + p.shoulder_strength * (excess / headroom));
        let scale = (compressed / luma).min(1.0);
        lin[0] *= scale;
        lin[1] *= scale;
        lin[2] *= scale;
    }

    let post_luma = luminance(lin);
    if post_luma > p.spec_desat_start {
        let t = ((post_luma - p.spec_desat_start) / (1.0 - p.spec_desat_start)).clamp(0.0, 1.0);
        let desat = t * t * p.spec_desat_amount;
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
            + p.shadow_lift * (1.0 - v) * (1.0 - v)
            + p.midtone_lift * 4.0 * v * (1.0 - v);
        *ch = (0.5 + (lifted - 0.5) * p.contrast).clamp(0.0, 1.0);
    }

    if p.selective_hsl {
        graded = apply_selective_hsl(graded);
    }

    let srgb_luma = luminance(graded);
    let max_c = graded[0].max(graded[1]).max(graded[2]);
    let min_c = graded[0].min(graded[1]).min(graded[2]);
    let chroma = max_c - min_c;
    let sat_factor = p.saturation * (1.0 - p.high_sat_rolloff * chroma * chroma);

    for ch in &mut graded {
        *ch = srgb_luma + (*ch - srgb_luma) * sat_factor;
    }

    let mid_w = 4.0 * srgb_luma * (1.0 - srgb_luma);
    let shadow_w = (1.0 - srgb_luma).powi(2);
    for i in 0..3 {
        graded[i] = (graded[i] + p.mid_tint[i] * mid_w + p.shadow_tint[i] * shadow_w).clamp(0.0, 1.0);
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

    h += -1.5 * skin_w + 4.5 * green_w - 1.5 * sky_w;
    h = h.rem_euclid(360.0);

    let sat_mult = 1.0 - 0.02 * skin_w - 0.07 * yellow_w - 0.09 * green_w - 0.02 * sky_w - 0.04 * red_w;
    s = (s * sat_mult).clamp(0.0, 1.0);
    l = (l + 0.014 * skin_w * mid_bell).clamp(0.0, 1.0);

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
    let (r, g, b) = (rgb[0], rgb[1], rgb[2]);
    let max = r.max(g).max(b);
    let min = r.min(g).min(b);
    let l = 0.5 * (max + min);
    let d = max - min;
    if d < 1e-6 {
        return (0.0, 0.0, l);
    }
    let s = if l > 0.5 { d / (2.0 - max - min) } else { d / (max + min) };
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
    let hp = h.rem_euclid(360.0) / 60.0;
    let x = c * (1.0 - ((hp % 2.0) - 1.0).abs());
    let (r1, g1, b1) = if hp < 1.0 {
        (c, x, 0.0)
    } else if hp < 2.0 {
        (x, c, 0.0)
    } else if hp < 3.0 {
        (0.0, c, x)
    } else if hp < 4.0 {
        (0.0, x, c)
    } else if hp < 5.0 {
        (x, 0.0, c)
    } else {
        (c, 0.0, x)
    };
    let m = l - 0.5 * c;
    [(r1 + m).clamp(0.0, 1.0), (g1 + m).clamp(0.0, 1.0), (b1 + m).clamp(0.0, 1.0)]
}

#[inline]
fn luminance(rgb: [f32; 3]) -> f32 {
    0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]
}

#[inline]
fn srgb_to_linear(c: f32) -> f32 {
    let c = c.clamp(0.0, 1.0);
    if c <= 0.04045 { c / 12.92 } else { ((c + 0.055) / 1.055).powf(2.4) }
}

#[inline]
fn linear_to_srgb(c: f32) -> f32 {
    let c = c.clamp(0.0, 1.0);
    if c <= 0.0031308 { c * 12.92 } else { 1.055 * c.powf(1.0 / 2.4) - 0.055 }
}
