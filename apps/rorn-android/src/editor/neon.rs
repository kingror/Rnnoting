use serde::{Deserialize, Serialize};

use super::transform::PreviewTransform;
use super::{EditorModelError, EditorResult, TimelineWindow};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum NeonTarget {
    VideoClip(u64),
    Shape(u64),
    Overlay(u64),
}

impl NeonTarget {
    fn validate(self) -> EditorResult<Self> {
        let id = match self {
            Self::VideoClip(id) | Self::Shape(id) | Self::Overlay(id) => id,
        };
        if id == 0 {
            return Err(EditorModelError::Invalid("neon target id"));
        }
        Ok(self)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct NeonColor {
    pub red: u8,
    pub green: u8,
    pub blue: u8,
    pub alpha: u8,
}

impl NeonColor {
    pub const CYAN: Self = Self { red: 0, green: 255, blue: 255, alpha: 255 };
    pub const WHITE: Self = Self { red: 255, green: 255, blue: 255, alpha: 255 };
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct NeonStyle {
    pub color: NeonColor,
    pub glow_radius_px: f32,
    pub intensity: f32,
    pub pulse_hz: f32,
    pub flicker: f32,
    pub outline: bool,
    pub tube: bool,
}

impl NeonStyle {
    pub fn new(color: NeonColor, glow_radius_px: f32, intensity: f32, pulse_hz: f32, flicker: f32, outline: bool, tube: bool) -> EditorResult<Self> {
        if !glow_radius_px.is_finite() || !intensity.is_finite() || !pulse_hz.is_finite() || !flicker.is_finite() {
            return Err(EditorModelError::NonFinite("neon style"));
        }
        if glow_radius_px < 0.0 || intensity < 0.0 || pulse_hz < 0.0 || !(0.0..=1.0).contains(&flicker) {
            return Err(EditorModelError::OutOfBounds("neon style"));
        }
        Ok(Self { color, glow_radius_px: glow_radius_px.min(256.0), intensity: intensity.min(2.0), pulse_hz: pulse_hz.min(20.0), flicker, outline, tube })
    }

    pub fn validate(self) -> EditorResult<Self> {
        if !self.glow_radius_px.is_finite() || !self.intensity.is_finite() || !self.pulse_hz.is_finite() || !self.flicker.is_finite() {
            return Err(EditorModelError::NonFinite("neon style"));
        }
        if !(0.0..=256.0).contains(&self.glow_radius_px)
            || !(0.0..=2.0).contains(&self.intensity)
            || !(0.0..=20.0).contains(&self.pulse_hz)
            || !(0.0..=1.0).contains(&self.flicker)
        {
            return Err(EditorModelError::OutOfBounds("neon style"));
        }
        Ok(self)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct NeonPlacement {
    pub target: NeonTarget,
    pub style: NeonStyle,
    pub transform: PreviewTransform,
    pub timeline: TimelineWindow,
}

impl NeonPlacement {
    pub fn new(target: NeonTarget, style: NeonStyle, transform: PreviewTransform, timeline: TimelineWindow) -> EditorResult<Self> {
        Ok(Self { target: target.validate()?, style: style.validate()?, transform, timeline })
    }

    pub fn validate(self) -> EditorResult<Self> {
        Self::new(self.target, self.style, self.transform, self.timeline)
    }

    pub fn set_timeline(&mut self, timeline: TimelineWindow) {
        self.timeline = timeline;
    }

    pub fn set_transform(&mut self, transform: PreviewTransform) {
        self.transform = transform;
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;
    use crate::editor::{Point2, Size2};

    #[test]
    fn neon_can_be_placed_scaled_and_timed_on_supported_targets() {
        let transform = PreviewTransform::new(Point2 { x: 0.4, y: 0.5 }, Size2::new(120.0, 120.0).expect("size"), 1.0, 1.0, 0.0).expect("transform");
        let timeline = TimelineWindow::from_milliseconds(500, 800).expect("timeline");
        let style = NeonStyle::new(NeonColor::CYAN, 40.0, 1.0, 1.5, 0.1, true, true).expect("neon style");
        let mut neon = NeonPlacement::new(NeonTarget::Shape(3), style, transform, timeline).expect("neon placement");
        neon.transform.move_to(Point2 { x: 0.8, y: 0.2 }).expect("drag");
        neon.transform.resize_by(2.0, true, Default::default()).expect("resize");
        assert_eq!(neon.transform.center(), Point2 { x: 0.8, y: 0.2 });
        assert_eq!(neon.transform.scale(), (2.0, 2.0));
        assert_eq!(neon.timeline.start_microseconds(), 500_000);
    }

    #[test]
    fn neon_parameters_are_clamped_and_invalid_values_rejected() {
        let bounded = NeonStyle::new(NeonColor::WHITE, 1_000.0, 10.0, 100.0, 1.0, false, false).expect("bounded");
        assert_eq!(bounded.glow_radius_px, 256.0);
        assert_eq!(bounded.intensity, 2.0);
        assert_eq!(bounded.pulse_hz, 20.0);
        assert!(NeonStyle::new(NeonColor::CYAN, -1.0, 1.0, 1.0, 0.0, false, false).is_err());
        assert!(NeonStyle::new(NeonColor::CYAN, 1.0, f32::NAN, 1.0, 0.0, false, false).is_err());
        assert!(NeonTarget::Shape(0).validate().is_err());
    }
}
