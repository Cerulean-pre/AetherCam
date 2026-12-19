pub mod enhance;
pub mod jni_bridge;
pub mod lut;
pub mod pipeline;
pub mod presets;

#[cfg(test)]
mod tests {
    use std::path::PathBuf;
    use std::time::{SystemTime, UNIX_EPOCH};

    use image::{Rgb, RgbImage};

    use crate::lut::Lut3D;
    use crate::pipeline::{
        crop_to_aspect, process_image_file, process_rgb_buffer, AspectRatio, ProcessConfig,
    };
    use crate::presets::{get_preset_lut, ColorPreset};

    #[test]
    fn cube_parser_parses_valid_2x2x2() {
        let cube = "\
# Sample identity 2x2x2 LUT
TITLE \"Test Identity\"
LUT_3D_SIZE 2
DOMAIN_MIN 0.0 0.0 0.0
DOMAIN_MAX 1.0 1.0 1.0
0.0 0.0 0.0
1.0 0.0 0.0
0.0 1.0 0.0
1.0 1.0 0.0
0.0 0.0 1.0
1.0 0.0 1.0
0.0 1.0 1.0
1.0 1.0 1.0
";
        let lut = Lut3D::from_cube_str(cube).expect("valid .cube should parse");
        assert_eq!(lut.size, 2);
        assert_eq!(lut.data.len(), 8);
        let sample = lut.sample_tetrahedral([0.25, 0.5, 0.75]);
        assert!((sample[0] - 0.25).abs() < 1e-5);
        assert!((sample[1] - 0.5).abs() < 1e-5);
        assert!((sample[2] - 0.75).abs() < 1e-5);
    }

    #[test]
    fn cube_parser_rejects_wrong_entry_count() {
        let cube = "\
LUT_3D_SIZE 2
0.0 0.0 0.0
1.0 0.0 0.0
";
        let err = Lut3D::from_cube_str(cube).unwrap_err();
        assert!(err.contains("Expected 8"));
    }

    #[test]
    fn tetrahedral_identity_exact_across_all_six_orderings() {
        let lut = Lut3D::identity(17);
        let cases = [
            [0.83, 0.41, 0.12],
            [0.83, 0.12, 0.41],
            [0.41, 0.12, 0.83],
            [0.41, 0.83, 0.12],
            [0.12, 0.83, 0.41],
            [0.12, 0.41, 0.83],
            [0.0, 0.0, 0.0],
            [1.0, 1.0, 1.0],
        ];
        for rgb in cases {
            let out = lut.sample_tetrahedral(rgb);
            for i in 0..3 {
                assert!(
                    (out[i] - rgb[i]).abs() < 1e-5,
                    "Mismatch for {:?} ch {}: got {}",
                    rgb,
                    i,
                    out[i]
                );
            }
        }
    }

    #[test]
    fn zero_strength_leaves_buffer_unchanged() {
        let lut = get_preset_lut(ColorPreset::WarmFilm);
        let original = vec![12u8, 128, 240, 200, 150, 100];
        let mut buf = original.clone();
        process_rgb_buffer(&mut buf, 2, lut, 0.0);
        assert_eq!(buf, original);
    }

    #[test]
    fn natural_preset_softens_highlights_and_keeps_gray_balanced() {
        let lut = get_preset_lut(ColorPreset::Natural);
        assert_eq!(lut.size, 33);
        let bright = lut.sample_tetrahedral([0.92, 0.92, 0.92]);
        assert!(bright[0] < 0.92, "expected highlight roll-off below 0.92");
        assert!(
            (bright[0] - bright[2]).abs() < 0.035,
            "neutral bright gray should stay warm-balanced: {:?}",
            bright
        );

        let mid = lut.sample_tetrahedral([0.5, 0.5, 0.5]);
        assert!(
            mid[0] >= 0.50,
            "expected airy midtone lift without darkening: {:?}",
            mid
        );
        assert!(
            (mid[0] - mid[2]).abs() < 0.035,
            "neutral mid gray should stay warm-balanced: {:?}",
            mid
        );

        let neon_green = [0.2, 0.85, 0.2];
        let calm_green = lut.sample_tetrahedral(neon_green);
        let orig_chroma = neon_green[1] - neon_green[0].min(neon_green[2]);
        let new_chroma = calm_green[1] - calm_green[0].min(calm_green[2]);
        assert!(
            new_chroma < orig_chroma,
            "expected neon green saturation to calm: orig={} new={}",
            orig_chroma,
            new_chroma
        );
    }

    #[test]
    fn process_image_file_rotates_and_writes_jpeg() {
        let unique = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir: PathBuf = std::env::temp_dir().join(format!("aethercam_test_{}", unique));
        std::fs::create_dir_all(&dir).unwrap();
        let input_path = dir.join("in.jpg");
        let output_path = dir.join("out.jpg");

        let img = RgbImage::from_fn(40, 30, |x, y| {
            Rgb([(x * 6) as u8, (y * 8) as u8, 128])
        });
        img.save(&input_path).unwrap();

        let metrics = process_image_file(
            &input_path,
            &output_path,
            ProcessConfig {
                preset: ColorPreset::Natural,
                strength: 1.0,
                rotation_degrees: 90,
                aspect_ratio: AspectRatio::Ratio4x3,
                jpeg_quality: 94,
            },
        )
        .expect("pipeline should succeed");

        assert_eq!(metrics.width, 30);
        assert_eq!(metrics.height, 40);
        let out_img = image::open(&output_path).unwrap();
        assert_eq!(out_img.width(), 30);
        assert_eq!(out_img.height(), 40);

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn crop_to_aspect_crops_square_and_16x9() {
        let portrait = image::DynamicImage::ImageRgb8(RgbImage::new(300, 400));
        let sq = crop_to_aspect(portrait.clone(), AspectRatio::Square1x1);
        assert_eq!(sq.width(), 300);
        assert_eq!(sq.height(), 300);

        let wide_p = crop_to_aspect(portrait, AspectRatio::Ratio16x9);
        assert_eq!(wide_p.width(), 225);
        assert_eq!(wide_p.height(), 400);

        let landscape = image::DynamicImage::ImageRgb8(RgbImage::new(400, 300));
        let wide_l = crop_to_aspect(landscape, AspectRatio::Ratio16x9);
        assert_eq!(wide_l.width(), 400);
        assert_eq!(wide_l.height(), 225);
    }

    #[test]
    fn enhance_reduces_chroma_noise_and_preserves_sharp_edge() {
        let w = 16usize;
        let h = 16usize;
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
        let chroma_var_before: i32 = noisy
            .chunks_exact(3)
            .map(|p| (p[0] as i32 - p[2] as i32).abs())
            .sum();

        crate::enhance::enhance_rgb_buffer(&mut noisy, w, h);

        let chroma_var_after: i32 = noisy
            .chunks_exact(3)
            .map(|p| (p[0] as i32 - p[2] as i32).abs())
            .sum();
        assert!(
            chroma_var_after < chroma_var_before / 2,
            "expected chroma noise reduction: before={} after={}",
            chroma_var_before,
            chroma_var_after
        );

        let mut edge = vec![0u8; w * h * 3];
        for y in 0..h {
            for x in 0..w {
                let val = if x < w / 2 { 40u8 } else { 210u8 };
                let idx = (y * w + x) * 3;
                edge[idx] = val;
                edge[idx + 1] = val;
                edge[idx + 2] = val;
            }
        }
        crate::enhance::enhance_rgb_buffer(&mut edge, w, h);
        let left_px = edge[(8 * w + 7) * 3];
        let right_px = edge[(8 * w + 8) * 3];
        assert!(
            right_px.saturating_sub(left_px) >= 165,
            "expected sharp edge preserved: left={} right={}",
            left_px,
            right_px
        );
    }
}
