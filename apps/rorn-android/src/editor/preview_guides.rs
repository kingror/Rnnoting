use serde::{Deserialize, Serialize};

use super::{EditorModelError, EditorResult};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SafeZoneKind {
    TopControls,
    Captions,
    BottomControls,
    ThumbReach,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct NormalizedRect {
    pub left: f32,
    pub top: f32,
    pub right: f32,
    pub bottom: f32,
}

impl NormalizedRect {
    pub fn new(left: f32, top: f32, right: f32, bottom: f32) -> EditorResult<Self> {
        if !left.is_finite() || !top.is_finite() || !right.is_finite() || !bottom.is_finite() {
            return Err(EditorModelError::NonFinite("safe-zone bounds"));
        }
        if !(0.0..=1.0).contains(&left)
            || !(0.0..=1.0).contains(&top)
            || !(0.0..=1.0).contains(&right)
            || !(0.0..=1.0).contains(&bottom)
            || left >= right
            || top >= bottom
        {
            return Err(EditorModelError::OutOfBounds("safe-zone bounds"));
        }
        Ok(Self { left, top, right, bottom })
    }

    pub const fn intersects(self, other: Self) -> bool {
        self.left < other.right && other.left < self.right && self.top < other.bottom && other.top < self.bottom
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct SafeZoneRegion {
    pub kind: SafeZoneKind,
    pub bounds: NormalizedRect,
}

const fn rect(left: f32, top: f32, right: f32, bottom: f32) -> NormalizedRect {
    NormalizedRect { left, top, right, bottom }
}

const PORTRAIT_ZONES: [SafeZoneRegion; 4] = [
    SafeZoneRegion { kind: SafeZoneKind::TopControls, bounds: rect(0.0, 0.0, 1.0, 0.11) },
    SafeZoneRegion { kind: SafeZoneKind::Captions, bounds: rect(0.08, 0.66, 0.92, 0.80) },
    SafeZoneRegion { kind: SafeZoneKind::BottomControls, bounds: rect(0.0, 0.79, 1.0, 1.0) },
    SafeZoneRegion { kind: SafeZoneKind::ThumbReach, bounds: rect(0.28, 0.78, 0.72, 1.0) },
];

const LANDSCAPE_ZONES: [SafeZoneRegion; 4] = [
    SafeZoneRegion { kind: SafeZoneKind::TopControls, bounds: rect(0.0, 0.0, 1.0, 0.10) },
    SafeZoneRegion { kind: SafeZoneKind::Captions, bounds: rect(0.08, 0.70, 0.92, 0.84) },
    SafeZoneRegion { kind: SafeZoneKind::BottomControls, bounds: rect(0.0, 0.82, 1.0, 1.0) },
    SafeZoneRegion { kind: SafeZoneKind::ThumbReach, bounds: rect(0.34, 0.80, 0.66, 1.0) },
];

const SQUARE_ZONES: [SafeZoneRegion; 4] = [
    SafeZoneRegion { kind: SafeZoneKind::TopControls, bounds: rect(0.0, 0.0, 1.0, 0.10) },
    SafeZoneRegion { kind: SafeZoneKind::Captions, bounds: rect(0.08, 0.66, 0.92, 0.80) },
    SafeZoneRegion { kind: SafeZoneKind::BottomControls, bounds: rect(0.0, 0.80, 1.0, 1.0) },
    SafeZoneRegion { kind: SafeZoneKind::ThumbReach, bounds: rect(0.30, 0.78, 0.70, 1.0) },
];

/// Platform UI/caption conflict areas for a chosen canvas ratio. Returned statically, without allocation.
pub fn safe_zone_regions(preset: super::SafeZonePreset, width: u32, height: u32) -> EditorResult<&'static [SafeZoneRegion]> {
    if width == 0 || height == 0 {
        return Err(EditorModelError::Invalid("safe-zone canvas"));
    }
    let preset = match preset {
        super::SafeZonePreset::Auto if height > width => super::SafeZonePreset::Portrait9x16,
        super::SafeZonePreset::Auto if width > height => super::SafeZonePreset::Landscape16x9,
        super::SafeZonePreset::Auto => super::SafeZonePreset::Square,
        explicit => explicit,
    };
    Ok(match preset {
        super::SafeZonePreset::Auto => &SQUARE_ZONES,
        super::SafeZonePreset::Portrait9x16 => &PORTRAIT_ZONES,
        super::SafeZonePreset::Landscape16x9 => &LANDSCAPE_ZONES,
        super::SafeZonePreset::Square => &SQUARE_ZONES,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::editor::SafeZonePreset;

    #[test]
    fn safe_zone_profiles_follow_canvas_orientation_and_report_collisions() {
        let portrait = safe_zone_regions(SafeZonePreset::Auto, 1080, 1920).expect("portrait zones");
        let square = safe_zone_regions(SafeZonePreset::Auto, 1080, 1080).expect("square zones");
        assert_eq!(portrait[0].kind, SafeZoneKind::TopControls);
        assert!(portrait[3].bounds.intersects(NormalizedRect::new(0.4, 0.9, 0.6, 0.98).expect("overlay")));
        assert_ne!(portrait[3].bounds, square[3].bounds);
        assert!(safe_zone_regions(SafeZonePreset::Auto, 0, 1920).is_err());
        assert!(NormalizedRect::new(0.8, 0.4, 0.2, 0.9).is_err());
        assert!(NormalizedRect::new(0.0, 0.0, f32::NAN, 1.0).is_err());
    }
}
