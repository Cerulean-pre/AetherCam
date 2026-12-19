use rayon::prelude::*;

pub fn enhance_photo_rgb(
    pixels: &mut [u8],
    width: usize,
    height: usize,
    clarity: f32,
    hd_mode: bool,
) {
    if width < 5 || height < 5 || pixels.len() < width * height * 3 {
        return;
    }

    let c = clarity.clamp(0.0, 1.0);
    let count = width * height;
    let mut y_plane = vec![0.0_f32; count];
    let mut cb_plane = vec![0.0_f32; count];
    let mut cr_plane = vec![0.0_f32; count];

    y_plane
        .par_chunks_mut(width)
        .zip(cb_plane.par_chunks_mut(width))
        .zip(cr_plane.par_chunks_mut(width))
        .zip(pixels.par_chunks(width * 3))
        .for_each(|(((y_row, cb_row), cr_row), rgb_row)| {
            for x in 0..width {
                let r = rgb_row[x * 3] as f32;
                let g = rgb_row[x * 3 + 1] as f32;
                let b = rgb_row[x * 3 + 2] as f32;
                let y = 0.2126 * r + 0.7152 * g + 0.0722 * b;
                y_row[x] = y;
                cb_row[x] = (b - y) / 1.8556;
                cr_row[x] = (r - y) / 1.5748;
            }
        });

    let cb_clean = blur_separable_5tap(&cb_plane, width, height);
    let cr_clean = blur_separable_5tap(&cr_plane, width, height);

    let edge_thresh = if hd_mode { 12.0 } else { 8.5 };
    let y_denoised = bilateral_luma_3x3(&y_plane, width, height, edge_thresh);
    let y_fine_blur = blur_separable_3tap(&y_denoised, width, height);
    let y_mid_blur = blur_separable_5tap(&y_denoised, width, height);

    let deadzone = 3.0_f32;
    let fine_amount = c * 0.70 + if hd_mode { 0.45 } else { 0.0 };
    let mid_amount = c * 0.22 + if hd_mode { 0.14 } else { 0.0 };
    let max_boost = if hd_mode { 32.0 } else { 24.0 };

    pixels
        .par_chunks_mut(width * 3)
        .enumerate()
        .for_each(|(row_idx, rgb_row)| {
            let offset = row_idx * width;
            for x in 0..width {
                let idx = offset + x;
                let y_d = y_denoised[idx];

                let fine = y_d - y_fine_blur[idx];
                let abs_f = fine.abs();
                let fine_cored = if abs_f <= deadzone {
                    0.0
                } else {
                    fine.signum() * (abs_f - deadzone)
                };

                let mid = y_d - y_mid_blur[idx];
                let mid_cored = if mid.abs() <= 4.0 {
                    0.0
                } else {
                    mid.signum() * (mid.abs() - 4.0)
                };

                let boost = (fine_cored * fine_amount + mid_cored * mid_amount)
                    .clamp(-max_boost, max_boost);
                let y_final = (y_d + boost).clamp(0.0, 255.0);

                let cb = cb_clean[idx];
                let cr = cr_clean[idx];

                let r = y_final + 1.5748 * cr;
                let b = y_final + 1.8556 * cb;
                let g = (y_final - 0.2126 * r - 0.0722 * b) / 0.7152;

                rgb_row[x * 3] = r.round().clamp(0.0, 255.0) as u8;
                rgb_row[x * 3 + 1] = g.round().clamp(0.0, 255.0) as u8;
                rgb_row[x * 3 + 2] = b.round().clamp(0.0, 255.0) as u8;
            }
        });
}

fn blur_separable_5tap(src: &[f32], width: usize, height: usize) -> Vec<f32> {
    let mut temp = vec![0.0_f32; src.len()];
    let mut dst = vec![0.0_f32; src.len()];
    let weights = [1.0_f32, 4.0, 6.0, 4.0, 1.0];
    let norm = 1.0 / 16.0;

    temp.par_chunks_mut(width).enumerate().for_each(|(y, out_row)| {
        let row = &src[y * width..(y + 1) * width];
        let max_x = width - 1;
        for x in 0..width {
            let mut sum = 0.0_f32;
            for (k, &w) in weights.iter().enumerate() {
                let sx = (x as isize + k as isize - 2).clamp(0, max_x as isize) as usize;
                sum += row[sx] * w;
            }
            out_row[x] = sum * norm;
        }
    });

    dst.par_chunks_mut(width).enumerate().for_each(|(y, out_row)| {
        let max_y = height - 1;
        let y0 = (y as isize - 2).clamp(0, max_y as isize) as usize * width;
        let y1 = (y as isize - 1).clamp(0, max_y as isize) as usize * width;
        let y2 = y * width;
        let y3 = (y + 1).min(max_y) * width;
        let y4 = (y + 2).min(max_y) * width;
        for x in 0..width {
            out_row[x] = (temp[y0 + x] + 4.0 * temp[y1 + x] + 6.0 * temp[y2 + x] + 4.0 * temp[y3 + x] + temp[y4 + x]) * norm;
        }
    });

    dst
}

fn blur_separable_3tap(src: &[f32], width: usize, height: usize) -> Vec<f32> {
    let mut temp = vec![0.0_f32; src.len()];
    let mut dst = vec![0.0_f32; src.len()];

    temp.par_chunks_mut(width).enumerate().for_each(|(y, out_row)| {
        let row = &src[y * width..(y + 1) * width];
        let max_x = width - 1;
        for x in 0..width {
            let xl = x.saturating_sub(1);
            let xr = (x + 1).min(max_x);
            out_row[x] = (row[xl] + 2.0 * row[x] + row[xr]) * 0.25;
        }
    });

    dst.par_chunks_mut(width).enumerate().for_each(|(y, out_row)| {
        let max_y = height - 1;
        let yt = y.saturating_sub(1) * width;
        let ym = y * width;
        let yb = (y + 1).min(max_y) * width;
        for x in 0..width {
            out_row[x] = (temp[yt + x] + 2.0 * temp[ym + x] + temp[yb + x]) * 0.25;
        }
    });

    dst
}

fn bilateral_luma_3x3(src: &[f32], width: usize, height: usize, edge_thresh: f32) -> Vec<f32> {
    let mut dst = vec![0.0_f32; src.len()];
    let inv_two_sigma2 = 1.0 / (2.0 * edge_thresh * edge_thresh);
    let max_x = width - 1;
    let max_y = height - 1;

    dst.par_chunks_mut(width).enumerate().for_each(|(y, out_row)| {
        let ym = y * width;
        let yt = y.saturating_sub(1) * width;
        let yb = (y + 1).min(max_y) * width;
        for x in 0..width {
            let center = src[ym + x];
            let xl = x.saturating_sub(1);
            let xr = (x + 1).min(max_x);

            let mut sum = center * 2.0;
            let mut w_sum = 2.0_f32;
            let neighbors = [
                (src[yt + x], 1.0_f32),
                (src[yb + x], 1.0),
                (src[ym + xl], 1.0),
                (src[ym + xr], 1.0),
                (src[yt + xl], 0.5),
                (src[yt + xr], 0.5),
                (src[yb + xl], 0.5),
                (src[yb + xr], 0.5),
            ];
            for &(val, spatial_w) in &neighbors {
                let diff = val - center;
                let w = spatial_w * (-(diff * diff) * inv_two_sigma2).exp();
                sum += val * w;
                w_sum += w;
            }
            out_row[x] = sum / w_sum;
        }
    });

    dst
}
