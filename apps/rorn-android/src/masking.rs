use rorn_engine::Session;
use serde_json::json;

use crate::{MobileError, edits};

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum MaskShape {
    Rectangle,
    Circle,
    Ellipse,
    Linear,
    Polygon,
}

pub(crate) fn add(s: &mut Session, clip: u64, shape: MaskShape, invert: bool, feather: f64) -> Result<u64, MobileError> {
    let shape_name = match shape {
        MaskShape::Rectangle => "rectangle",
        MaskShape::Circle | MaskShape::Ellipse => "ellipse",
        MaskShape::Linear => "polygon",
        MaskShape::Polygon => "polygon",
    };
    let result = edits::ex(s, "masks.add", json!({
        "clip": clip,
        "effect": "opacity",
        "shape": shape_name,
    }))?;
    let mask = result.get("mask").and_then(|v| v.as_u64()).unwrap_or(0);
    edits::ex(s, "masks.set", json!({
        "clip": clip,
        "effect": "opacity",
        "mask": mask,
        "inverted": invert,
        "feather": feather.max(0.0),
    }))?;
    edits::settle(s);
    Ok(mask)
}

pub(crate) fn set(s: &mut Session, clip: u64, mask: u64, inverted: bool, feather: f64, expansion: f64) -> Result<(), MobileError> {
    edits::ex(s, "masks.set", json!({
        "clip": clip,
        "effect": "opacity",
        "mask": mask,
        "inverted": inverted,
        "feather": feather.max(0.0),
        "expansion": expansion,
    }))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn remove(s: &mut Session, clip: u64, mask: u64) -> Result<(), MobileError> {
    edits::ex(s, "masks.remove", json!({
        "clip": clip,
        "effect": "opacity",
        "mask": mask,
    }))?;
    edits::settle(s);
    Ok(())
}
