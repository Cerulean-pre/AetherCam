pub mod enhance;
pub mod jni_bridge;
pub mod lut;
pub mod pipeline;
pub mod styles;

#[cfg(test)]
mod tests {
    use std::path::PathBuf;
    use std::time::{SystemTime, UNIX_EPOCH};

    use image::{Rgb, RgbImage};

    use crate::enhance::enhance_photo_rgb;
    use crate::lut::Lut3D;
    use crate::pipeline::{process_photo_file, EditParams};
    use crate::styles::{get_style_lut, PhotoStyle};

    fn temp_dir(tag: &str) -> PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!("aether_photo_{}_{}", tag, nanos));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn cube_parser_parses_2x2x2() {
        let cube = "\
# comment
TITLE \"Id\"
LUT_3D_SIZE 2
0 0 0
1 0 0
0 1 0
1 1 0
0 0 1
1 0 1
0 1 1
1 1 1
";
        let lut = Lut3D::from_cube_str(cube).unwrap();
        let s = lut.sample_tetrahedral([0.2, 0.5, 0.8]);
        assert!((s[0] - 0.2).abs() < 1e-5);
        assert!((s[1] - 0.5).abs() < 1e-5);
        assert!((s[2] - 0.8).abs() < 1e-5);
    }

    #[test]
    fn tetrahedral_identity_exact_all_orderings() {
        let lut = Lut3D::identity(17);
        for rgb in [
            [0.83, 0.41, 0.12],
            [0.83, 0.12, 0.41],
            [0.41, 0.12, 0.83],
            [0.41, 0.83, 0.12],
            [0.12, 0.83, 0.41],
            [0.12, 0.41, 0.83],
        ] {
            let out = lut.sample_tetrahedral(rgb);
            for i in 0..3 {
                assert!((out[i] - rgb[i]).abs() < 1e-5);
            }
        }
    }

    #[test]
    fn styles_sanity_checks() {
        let nat = get_style_lut(PhotoStyle::Natural);
        let glow = get_style_lut(PhotoStyle::Glow);
        let rich = get_style_lut(PhotoStyle::Rich);
        let cool = get_style_lut(PhotoStyle::Cool);

        assert_eq!(nat.size, 33);
        assert!(nat.sample_tetrahedral([0.92, 0.92, 0.92])[0] < 0.92);
        assert!(glow.sample_tetrahedral([0.5, 0.5, 0.5])[0] > nat.sample_tetrahedral([0.5, 0.5, 0.5])[0]);
        assert!(rich.sample_tetrahedral([0.2, 0.2, 0.2])[0] < glow.sample_tetrahedral([0.2, 0.2, 0.2])[0]);
        let c_mid = cool.sample_tetrahedral([0.5, 0.5, 0.5]);
        assert!(c_mid[2] > c_mid[0]);
    }

    #[test]
    fn enhance_reduces_chroma_noise_and_keeps_sharp_edges() {
        let (w, h) = (16usize, 16usize);
        let mut noisy = vec![0u8; w * h * 3];
        for y in 0..h {
            for x in 0..w {
                let idx = (y * w + x) * 3;
                let alt = if (x + y) % 2 == 0 { 1i16 } else { -1i16 };
                noisy[idx] = (140 + alt * 20) as u8;
                noisy[idx + 1] = 140;
                noisy[idx + 2] = (140 - alt * 20) as u8;
            }
        }
        let before: i32 = noisy.chunks_exact(3).map(|p| (p[0] as i32 - p[2] as i32).abs()).sum();
        enhance_photo_rgb(&mut noisy, w, h, 0.5, false);
        let after: i32 = noisy.chunks_exact(3).map(|p| (p[0] as i32 - p[2] as i32).abs()).sum();
        assert!(after < before / 2);

        let mut edge = vec![0u8; w * h * 3];
        for y in 0..h {
            for x in 0..w {
                let v = if x < w / 2 { 40u8 } else { 210u8 };
                let idx = (y * w + x) * 3;
                edge[idx] = v;
                edge[idx + 1] = v;
                edge[idx + 2] = v;
            }
        }
        enhance_photo_rgb(&mut edge, w, h, 0.5, true);
        let left = edge[(8 * w + 7) * 3];
        let right = edge[(8 * w + 8) * 3];
        assert!(right.saturating_sub(left) >= 165);
    }

    #[test]
    fn hd_mode_upscales_low_res_export() {
        let dir = temp_dir("upscale");
        let input = dir.join("in.jpg");
        let output = dir.join("out.jpg");
        RgbImage::from_fn(200, 100, |x, y| Rgb([x as u8, y as u8, 128]))
            .save(&input)
            .unwrap();

        let m = process_photo_file(
            &input,
            &output,
            EditParams {
                style_id: 0,
                intensity: 0.85,
                clarity: 0.4,
                hd_mode: true,
                max_dimension: 0,
                ..Default::default()
            },
        )
        .unwrap();

        assert_eq!(m.width, 300);
        assert_eq!(m.height, 150);
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn preview_mode_downscales_and_rotates() {
        let dir = temp_dir("preview");
        let input = dir.join("in.jpg");
        let output = dir.join("out.jpg");
        RgbImage::from_fn(400, 200, |x, y| Rgb([(x / 2) as u8, y as u8, 120]))
            .save(&input)
            .unwrap();

        let m = process_photo_file(
            &input,
            &output,
            EditParams {
                style_id: 1,
                intensity: 0.85,
                clarity: 0.3,
                light: 0.2,
                warmth: 0.1,
                max_dimension: 160,
                rotation_degrees: 90,
                ..Default::default()
            },
        )
        .unwrap();

        assert_eq!(m.width, 80);
        assert_eq!(m.height, 160);
        let _ = std::fs::remove_dir_all(&dir);
    }
}
