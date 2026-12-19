#[derive(Debug, Clone)]
pub struct Lut3D {
    pub size: usize,
    pub domain_min: [f32; 3],
    pub domain_max: [f32; 3],
    pub data: Vec<[f32; 3]>,
}

impl Lut3D {
    pub fn identity(size: usize) -> Self {
        Self::from_fn(size, |rgb| rgb)
    }

    pub fn from_fn<F>(size: usize, f: F) -> Self
    where
        F: Fn([f32; 3]) -> [f32; 3],
    {
        assert!(size >= 2, "LUT size must be at least 2");
        let denom = (size - 1) as f32;
        let mut data = Vec::with_capacity(size * size * size);
        for b in 0..size {
            let bf = b as f32 / denom;
            for g in 0..size {
                let gf = g as f32 / denom;
                for r in 0..size {
                    let rf = r as f32 / denom;
                    let out = f([rf, gf, bf]);
                    data.push([
                        out[0].clamp(0.0, 1.0),
                        out[1].clamp(0.0, 1.0),
                        out[2].clamp(0.0, 1.0),
                    ]);
                }
            }
        }
        Self {
            size,
            domain_min: [0.0, 0.0, 0.0],
            domain_max: [1.0, 1.0, 1.0],
            data,
        }
    }

    pub fn from_cube_str(content: &str) -> Result<Self, String> {
        let mut size: Option<usize> = None;
        let mut domain_min = [0.0_f32, 0.0, 0.0];
        let mut domain_max = [1.0_f32, 1.0, 1.0];
        let mut data: Vec<[f32; 3]> = Vec::new();

        for (line_idx, raw_line) in content.lines().enumerate() {
            let line = raw_line.split('#').next().unwrap_or("").trim();
            if line.is_empty() {
                continue;
            }

            if let Some(rest) = line.strip_prefix("TITLE") {
                let _ = rest;
                continue;
            }
            if let Some(rest) = line.strip_prefix("LUT_3D_SIZE") {
                let parsed = rest
                    .trim()
                    .parse::<usize>()
                    .map_err(|_| format!("Invalid LUT_3D_SIZE at line {}", line_idx + 1))?;
                if !(2..=129).contains(&parsed) {
                    return Err(format!("LUT_3D_SIZE out of range (2..=129): {}", parsed));
                }
                size = Some(parsed);
                data.reserve(parsed * parsed * parsed);
                continue;
            }
            if line.starts_with("LUT_1D_SIZE") {
                return Err("1D LUT files are not supported".to_string());
            }
            if let Some(rest) = line.strip_prefix("DOMAIN_MIN") {
                domain_min = parse_triplet(rest, line_idx + 1)?;
                continue;
            }
            if let Some(rest) = line.strip_prefix("DOMAIN_MAX") {
                domain_max = parse_triplet(rest, line_idx + 1)?;
                continue;
            }

            let rgb = parse_triplet(line, line_idx + 1)?;
            data.push(rgb);
        }

        let size = size.ok_or_else(|| "Missing LUT_3D_SIZE header".to_string())?;
        let expected = size * size * size;
        if data.len() != expected {
            return Err(format!(
                "Expected {} LUT entries for size {}, found {}",
                expected,
                size,
                data.len()
            ));
        }

        for i in 0..3 {
            if (domain_max[i] - domain_min[i]).abs() < f32::EPSILON {
                return Err(format!("Invalid zero-span domain on channel {}", i));
            }
        }

        Ok(Self {
            size,
            domain_min,
            domain_max,
            data,
        })
    }

    #[inline]
    fn at(&self, r: usize, g: usize, b: usize) -> [f32; 3] {
        self.data[(b * self.size + g) * self.size + r]
    }

    #[inline]
    pub fn sample_tetrahedral(&self, rgb: [f32; 3]) -> [f32; 3] {
        let max_idx = (self.size - 1) as f32;
        let nr = ((rgb[0] - self.domain_min[0]) / (self.domain_max[0] - self.domain_min[0]))
            .clamp(0.0, 1.0);
        let ng = ((rgb[1] - self.domain_min[1]) / (self.domain_max[1] - self.domain_min[1]))
            .clamp(0.0, 1.0);
        let nb = ((rgb[2] - self.domain_min[2]) / (self.domain_max[2] - self.domain_min[2]))
            .clamp(0.0, 1.0);

        let xr = nr * max_idx;
        let yg = ng * max_idx;
        let zb = nb * max_idx;

        let r0 = (xr.floor() as usize).min(self.size - 1);
        let g0 = (yg.floor() as usize).min(self.size - 1);
        let b0 = (zb.floor() as usize).min(self.size - 1);

        let r1 = (r0 + 1).min(self.size - 1);
        let g1 = (g0 + 1).min(self.size - 1);
        let b1 = (b0 + 1).min(self.size - 1);

        let dr = xr - r0 as f32;
        let dg = yg - g0 as f32;
        let db = zb - b0 as f32;

        let c000 = self.at(r0, g0, b0);
        let c111 = self.at(r1, g1, b1);

        let (a, b, c, wa, wb, wc) = if dr >= dg {
            if dg >= db {
                (self.at(r1, g0, b0), self.at(r1, g1, b0), c111, dr, dg, db)
            } else if dr >= db {
                (self.at(r1, g0, b0), self.at(r1, g0, b1), c111, dr, db, dg)
            } else {
                (self.at(r0, g0, b1), self.at(r1, g0, b1), c111, db, dr, dg)
            }
        } else if dr >= db {
            (self.at(r0, g1, b0), self.at(r1, g1, b0), c111, dg, dr, db)
        } else if dg >= db {
            (self.at(r0, g1, b0), self.at(r0, g1, b1), c111, dg, db, dr)
        } else {
            (self.at(r0, g0, b1), self.at(r0, g1, b1), c111, db, dg, dr)
        };

        let mut out = [0.0_f32; 3];
        for i in 0..3 {
            out[i] = (c000[i]
                + wa * (a[i] - c000[i])
                + wb * (b[i] - a[i])
                + wc * (c[i] - b[i]))
                .clamp(0.0, 1.0);
        }
        out
    }
}

fn parse_triplet(text: &str, line_num: usize) -> Result<[f32; 3], String> {
    let mut parts = text.split_whitespace();
    let r = parts
        .next()
        .ok_or_else(|| format!("Missing R component at line {}", line_num))?
        .parse::<f32>()
        .map_err(|_| format!("Invalid R component at line {}", line_num))?;
    let g = parts
        .next()
        .ok_or_else(|| format!("Missing G component at line {}", line_num))?
        .parse::<f32>()
        .map_err(|_| format!("Invalid G component at line {}", line_num))?;
    let b = parts
        .next()
        .ok_or_else(|| format!("Missing B component at line {}", line_num))?
        .parse::<f32>()
        .map_err(|_| format!("Invalid B component at line {}", line_num))?;
    if parts.next().is_some() {
        return Err(format!("Unexpected extra token at line {}", line_num));
    }
    Ok([r, g, b])
}
