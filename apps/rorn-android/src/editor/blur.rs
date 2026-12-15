use serde::Serialize;

use super::transform::{CanvasSize, Point2, PreviewTransform, ScaleBounds, Size2};
use super::{EditorModelError, EditorResult, TimelineWindow};

pub const MAX_BLUR_RADIUS_PX: f32 = 512.0;
pub const MAX_BLUR_FEATHER_PX: f32 = 512.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub enum BlurMode {
    Gaussian,
    Box,
    Pixelate,
    Mosaic,
}

/// A clip-scoped blur area. Its transform and timeline window use the same validated helpers as
/// GIF, text, and neon placements; rendering is left to the existing effects pipeline.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct BlurRegion {
    clip_id: u64,
    mode: BlurMode,
    radius_px: f32,
    strength: f32,
    feather_px: f32,
    transform: PreviewTransform,
    timeline: TimelineWindow,
}

impl BlurRegion {
    pub fn new(
        clip_id: u64,
        mode: BlurMode,
        radius_px: f32,
        strength: f32,
        feather_px: f32,
        transform: PreviewTransform,
        timeline: TimelineWindow,
    ) -> EditorResult<Self> {
        if clip_id == 0 {
            return Err(EditorModelError::Invalid("blur clip id"));
        }
        if !radius_px.is_finite() || !strength.is_finite() || !feather_px.is_finite() {
            return Err(EditorModelError::NonFinite("blur settings"));
        }
        if radius_px < 0.0 || !(0.0..=100.0).contains(&strength) || feather_px < 0.0 {
            return Err(EditorModelError::OutOfBounds("blur settings"));
        }
        Ok(Self { clip_id, mode, radius_px: radius_px.min(MAX_BLUR_RADIUS_PX), strength, feather_px: feather_px.min(MAX_BLUR_FEATHER_PX), transform, timeline })
    }

    pub const fn clip_id(self) -> u64 {
        self.clip_id
    }

    pub const fn mode(self) -> BlurMode {
        self.mode
    }

    pub const fn radius_px(self) -> f32 {
        self.radius_px
    }

    pub const fn strength(self) -> f32 {
        self.strength
    }

    pub const fn feather_px(self) -> f32 {
        self.feather_px
    }

    pub const fn transform(self) -> PreviewTransform {
        self.transform
    }

    pub const fn timeline(self) -> TimelineWindow {
        self.timeline
    }

    pub fn move_to(&mut self, normalized_center: Point2) -> EditorResult<()> {
        self.transform.move_to(normalized_center)
    }

    pub fn resize_to(&mut self, area_px: Size2, lock_aspect: bool, bounds: ScaleBounds) -> EditorResult<()> {
        self.transform.resize_to(area_px, lock_aspect, bounds)
    }

    pub fn clamp_to_frame_and_clip(&mut self, canvas: CanvasSize, clip_window: TimelineWindow) -> EditorResult<()> {
        self.transform.clamp_to_canvas(canvas)?;
        self.timeline = self.timeline.clamp_to_range(clip_window)?;
        Ok(())
    }

    pub fn set_timeline(&mut self, requested: TimelineWindow, clip_window: TimelineWindow) -> EditorResult<()> {
        self.timeline = requested.clamp_to_range(clip_window)?;
        Ok(())
    }

    pub fn set_strength(&mut self, strength: f32) -> EditorResult<()> {
        if !strength.is_finite() {
            return Err(EditorModelError::NonFinite("blur strength"));
        }
        if !(0.0..=100.0).contains(&strength) {
            return Err(EditorModelError::OutOfBounds("blur strength"));
        }
        self.strength = strength;
        Ok(())
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    fn region() -> BlurRegion {
        let transform =
            PreviewTransform::new(Point2 { x: 0.5, y: 0.5 }, Size2::new(240.0, 120.0).expect("valid area"), 1.0, 1.0, 0.0).expect("valid transform");
        BlurRegion::new(7, BlurMode::Gaussian, 32.0, 75.0, 12.0, transform, TimelineWindow::from_milliseconds(900, 1_000).expect("valid window"))
            .expect("valid blur")
    }

    #[test]
    fn blur_region_drag_resize_and_clip_clamping_reuse_shared_helpers() {
        let mut blur = region();
        blur.move_to(Point2 { x: 1.2, y: -0.5 }).expect("drag");
        blur.resize_to(Size2::new(480.0, 240.0).expect("area"), true, ScaleBounds::default()).expect("resize");
        blur.clamp_to_frame_and_clip(CanvasSize::new(1920, 1080).expect("canvas"), TimelineWindow::from_milliseconds(1_000, 500).expect("clip window"))
            .expect("bounded placement");
        assert_eq!(blur.timeline().start_microseconds(), 1_000_000);
        assert_eq!(blur.timeline().duration_microseconds(), 500_000);
        assert!(blur.transform().center().x < 1.0);
        assert!(blur.transform().center().y > 0.0);
        assert_eq!(blur.transform().scale(), (2.0, 2.0));
    }

    #[test]
    fn blur_strength_area_and_disjoint_time_inputs_are_checked_or_bounded() {
        let mut blur = region();
        assert!(blur.set_strength(f32::NAN).is_err());
        assert!(blur.set_strength(101.0).is_err());
        let too_late = TimelineWindow::from_milliseconds(3_000, 100).expect("valid window");
        let clip = TimelineWindow::from_milliseconds(0, 1_000).expect("valid window");
        assert!(blur.set_timeline(too_late, clip).is_err());
        assert!(BlurRegion::new(0, BlurMode::Mosaic, 1.0, 50.0, 0.0, region().transform(), region().timeline(),).is_err());
    }
}
