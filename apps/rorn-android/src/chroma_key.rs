use rorn_engine::Session;
use serde_json::json;

use crate::{MobileError, edits};

pub(crate) fn apply(s: &mut Session, clip: u64) -> Result<(), MobileError> {
    edits::ex(s, "effects.apply", json!({"clips": [clip], "effect": "ultra_key"}))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn set_param(s: &mut Session, clip: u64, param: &str, value: f64) -> Result<(), MobileError> {
    let value = if value.is_finite() { value } else { 0.0 };
    edits::ex(s, "effects.setParam", json!({
        "clip": clip,
        "effect": "ultra_key",
        "param": param,
        "value": value,
    }))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn set_key_color(s: &mut Session, clip: u64, red: f64, green: f64, blue: f64) -> Result<(), MobileError> {
    let color = format!(
        "#{:02x}{:02x}{:02x}",
        (red.clamp(0.0, 1.0) * 255.0).round() as u8,
        (green.clamp(0.0, 1.0) * 255.0).round() as u8,
        (blue.clamp(0.0, 1.0) * 255.0).round() as u8,
    );
    edits::ex(s, "effects.setParam", json!({
        "clip": clip,
        "effect": "ultra_key",
        "param": "key_color",
        "value": color,
    }))?;
    edits::settle(s);
    Ok(())
}
