use rorn_engine::Session;
use serde_json::json;

use crate::{MobileError, edits};

pub(crate) fn apply_lumetri(s: &mut Session, clip: u64) -> Result<(), MobileError> {
    edits::ex(s, "effects.apply", json!({"clips": [clip], "effect": "lumetri"}))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn set_param(s: &mut Session, clip: u64, param: &str, value: f64) -> Result<(), MobileError> {
    if !value.is_finite() {
        return Err(MobileError::Command("The color value must be finite.".into()));
    }
    edits::ex(s, "effects.setParam", json!({
        "clip": clip,
        "effect": "lumetri",
        "param": param,
        "value": value,
    }))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn set_wheel(s: &mut Session, clip: u64, wheel: &str, red: f64, green: f64, blue: f64) -> Result<(), MobileError> {
    let param = match wheel {
        "lift" | "shadows" => "wheel_shadows",
        "gamma" | "midtones" => "wheel_midtones",
        "gain" | "highlights" => "wheel_highlights",
        _ => return Err(MobileError::Command(format!("Unknown color wheel `{wheel}`."))),
    };
    if ![red, green, blue].into_iter().all(f64::is_finite) {
        return Err(MobileError::Command("Color wheel values must be finite.".into()));
    }
    let value = json!([red.clamp(-1.0, 1.0), green.clamp(-1.0, 1.0), blue.clamp(-1.0, 1.0)]);
    edits::ex(s, "effects.setParam", json!({
        "clip": clip,
        "effect": "lumetri",
        "param": param,
        "value": value,
    }))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn import_lut(s: &mut Session, path: &str) -> Result<String, MobileError> {
    let result = edits::ex(s, "lut.import", json!({"path": path}))?;
    let reference = result.get("ref").and_then(|v| v.as_str()).unwrap_or("");
    if reference.is_empty() {
        return Err(MobileError::Command("The LUT could not be imported.".into()));
    }
    edits::settle(s);
    Ok(reference.to_string())
}

pub(crate) fn set_look(s: &mut Session, clip: u64, lut: &str) -> Result<(), MobileError> {
    edits::ex(s, "lumetri.setLook", json!({"clip": clip, "lut": lut}))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn read_scopes(s: &mut Session) -> Result<String, MobileError> {
    let result = edits::ex(s, "scopes.read", json!({
        "scopes": ["waveform", "parade", "histogram", "vectorscopeYuv"],
        "paradeType": "rgb",
        "columns": 16,
        "peaks": 8,
        "scale": 0.5,
    }))?;
    Ok(result.to_string())
}
