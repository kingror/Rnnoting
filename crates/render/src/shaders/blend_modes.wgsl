// Reference shader formulas for RORN track blend modes.
// The CPU compositor is canonical; this source is kept for future GPU integration.

fn blend_normal(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return source;
}

fn blend_multiply(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return base * source;
}

fn blend_screen(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return 1.0 - (1.0 - base) * (1.0 - source);
}

fn blend_overlay(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    let low = 2.0 * base * source;
    let high = 1.0 - 2.0 * (1.0 - base) * (1.0 - source);
    return select(high, low, base <= vec3<f32>(0.5));
}

fn blend_darken(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return min(base, source);
}

fn blend_lighten(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return max(base, source);
}

fn blend_add(base: vec3<f32>, source: vec3<f32>) -> vec3<f32> {
    return min(vec3<f32>(1.0), base + source);
}
