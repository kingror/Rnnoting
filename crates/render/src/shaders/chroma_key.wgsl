// Ultra-style chroma key matte and spill suppression reference shader.
fn chroma_distance(rgb: vec3<f32>, key: vec3<f32>) -> f32 {
    let delta = rgb - key;
    return length(delta);
}

fn chroma_matte(rgb: vec3<f32>, key: vec3<f32>, tolerance: f32, soft: f32) -> f32 {
    let d = chroma_distance(rgb, key);
    let inner = tolerance;
    let outer = tolerance + soft;
    return smoothstep(inner, outer, d);
}

fn spill_suppression(rgb: vec3<f32>, key: vec3<f32>, amount: f32) -> vec3<f32> {
    let luma = dot(rgb, vec3<f32>(0.2126, 0.7152, 0.0722));
    let neutral = vec3<f32>(luma);
    return mix(rgb, neutral, amount * rgb.g);
}
