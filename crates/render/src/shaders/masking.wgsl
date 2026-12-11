// Mask coverage shader reference for rectangle, ellipse, split, and polygon masks.

fn ellipse_distance(p: vec2<f32>, center: vec2<f32>, radius: vec2<f32>) -> f32 {
    let q = (p - center) / max(radius, vec2<f32>(0.001));
    return length(q) - 1.0;
}

fn feather_mask(distance: f32, feather: f32) -> f32 {
    return 1.0 - smoothstep(-feather, feather, distance);
}
