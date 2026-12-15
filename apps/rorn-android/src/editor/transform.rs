use serde::{Deserialize, Serialize};

use super::{EditorModelError, EditorResult};

pub const MIN_PREVIEW_SCALE: f64 = 0.02;
pub const MAX_PREVIEW_SCALE: f64 = 20.0;
const MAX_CANVAS_SIDE: u32 = 16_384;
const MAX_OBJECT_SIDE: f64 = 1_000_000.0;

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Point2 {
    pub x: f64,
    pub y: f64,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct Size2 {
    pub width: f64,
    pub height: f64,
}

impl Size2 {
    pub fn new(width: f64, height: f64) -> EditorResult<Self> {
        if !width.is_finite() || !height.is_finite() {
            return Err(EditorModelError::NonFinite("preview size"));
        }
        if width <= 0.0 || height <= 0.0 || width > MAX_OBJECT_SIDE || height > MAX_OBJECT_SIDE {
            return Err(EditorModelError::OutOfBounds("preview size"));
        }
        Ok(Self { width, height })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct CanvasSize {
    pub width: u32,
    pub height: u32,
}

impl CanvasSize {
    pub fn new(width: u32, height: u32) -> EditorResult<Self> {
        if width == 0 || height == 0 || width > MAX_CANVAS_SIDE || height > MAX_CANVAS_SIDE {
            return Err(EditorModelError::OutOfBounds("canvas dimensions"));
        }
        Ok(Self { width, height })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct ScaleBounds {
    pub min: f64,
    pub max: f64,
}

impl ScaleBounds {
    pub fn new(min: f64, max: f64) -> EditorResult<Self> {
        if !min.is_finite() || !max.is_finite() {
            return Err(EditorModelError::NonFinite("scale bounds"));
        }
        if min <= 0.0 || max < min || max > MAX_PREVIEW_SCALE {
            return Err(EditorModelError::OutOfBounds("scale bounds"));
        }
        Ok(Self { min, max })
    }
}

impl Default for ScaleBounds {
    fn default() -> Self {
        Self { min: MIN_PREVIEW_SCALE, max: MAX_PREVIEW_SCALE }
    }
}

/// Shared preview transform: normalized center position, source-pixel bounds, independent scale,
/// and clockwise rotation. It is used by GIFs, text, and neon placements.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct PreviewTransform {
    center: Point2,
    source_size: Size2,
    scale_x: f64,
    scale_y: f64,
    rotation_degrees: f64,
}

impl PreviewTransform {
    pub fn new(center: Point2, source_size: Size2, scale_x: f64, scale_y: f64, rotation_degrees: f64) -> EditorResult<Self> {
        if !center.x.is_finite() || !center.y.is_finite() || !scale_x.is_finite() || !scale_y.is_finite() || !rotation_degrees.is_finite() {
            return Err(EditorModelError::NonFinite("preview transform"));
        }
        if scale_x <= 0.0 || scale_y <= 0.0 {
            return Err(EditorModelError::OutOfBounds("preview scale"));
        }
        Ok(Self {
            center: Point2 { x: center.x.clamp(0.0, 1.0), y: center.y.clamp(0.0, 1.0) },
            source_size: Size2::new(source_size.width, source_size.height)?,
            scale_x: scale_x.clamp(MIN_PREVIEW_SCALE, MAX_PREVIEW_SCALE),
            scale_y: scale_y.clamp(MIN_PREVIEW_SCALE, MAX_PREVIEW_SCALE),
            rotation_degrees: normalize_degrees(rotation_degrees),
        })
    }

    pub const fn center(self) -> Point2 {
        self.center
    }

    pub const fn source_size(self) -> Size2 {
        self.source_size
    }

    pub const fn scale(self) -> (f64, f64) {
        (self.scale_x, self.scale_y)
    }

    pub const fn rotation_degrees(self) -> f64 {
        self.rotation_degrees
    }

    pub fn move_to(&mut self, center: Point2) -> EditorResult<()> {
        if !center.x.is_finite() || !center.y.is_finite() {
            return Err(EditorModelError::NonFinite("preview position"));
        }
        self.center = Point2 { x: center.x.clamp(0.0, 1.0), y: center.y.clamp(0.0, 1.0) };
        Ok(())
    }

    /// Resize to a requested pixel box. With aspect lock, the requested box is treated as a
    /// bounding box and the object fits inside it without changing its aspect ratio.
    pub fn resize_to(&mut self, requested: Size2, lock_aspect: bool, bounds: ScaleBounds) -> EditorResult<()> {
        let requested = Size2::new(requested.width, requested.height)?;
        let bounds = ScaleBounds::new(bounds.min, bounds.max)?;
        let mut sx = requested.width / self.source_size.width;
        let mut sy = requested.height / self.source_size.height;
        if lock_aspect {
            let fit = sx.min(sy);
            sx = fit;
            sy = fit;
        }
        self.scale_x = sx.clamp(bounds.min, bounds.max);
        self.scale_y = sy.clamp(bounds.min, bounds.max);
        Ok(())
    }

    /// Scale both axes, or preserve aspect ratio by applying one bounded scale factor.
    pub fn resize_by(&mut self, factor: f64, lock_aspect: bool, bounds: ScaleBounds) -> EditorResult<()> {
        if !factor.is_finite() {
            return Err(EditorModelError::NonFinite("resize factor"));
        }
        if factor <= 0.0 {
            return Err(EditorModelError::OutOfBounds("resize factor"));
        }
        let bounds = ScaleBounds::new(bounds.min, bounds.max)?;
        if lock_aspect {
            let current = self.scale_x.min(self.scale_y);
            let next = bounded_product(current, factor, bounds);
            self.scale_x = next;
            self.scale_y = next;
        } else {
            self.scale_x = bounded_product(self.scale_x, factor, bounds);
            self.scale_y = bounded_product(self.scale_y, factor, bounds);
        }
        Ok(())
    }

    /// Keep the rotated object bounds inside the preview canvas. Oversized objects are centered
    /// on that axis rather than producing an invalid clamp range.
    pub fn clamp_to_canvas(&mut self, canvas: CanvasSize) -> EditorResult<()> {
        let canvas = CanvasSize::new(canvas.width, canvas.height)?;
        let radians = self.rotation_degrees.to_radians();
        let (sin, cos) = radians.sin_cos();
        let width = self.source_size.width * self.scale_x;
        let height = self.source_size.height * self.scale_y;
        let half_x = (width * cos.abs() + height * sin.abs()) / 2.0;
        let half_y = (width * sin.abs() + height * cos.abs()) / 2.0;
        if !half_x.is_finite() || !half_y.is_finite() {
            return Err(EditorModelError::Overflow);
        }
        let x = clamp_center(self.center.x * f64::from(canvas.width), half_x, f64::from(canvas.width));
        let y = clamp_center(self.center.y * f64::from(canvas.height), half_y, f64::from(canvas.height));
        self.center = Point2 { x: x / f64::from(canvas.width), y: y / f64::from(canvas.height) };
        Ok(())
    }
}

fn bounded_product(current: f64, factor: f64, bounds: ScaleBounds) -> f64 {
    if factor >= bounds.max / current {
        bounds.max
    } else if factor <= bounds.min / current {
        bounds.min
    } else {
        current * factor
    }
}

fn clamp_center(center: f64, half_extent: f64, canvas_extent: f64) -> f64 {
    if half_extent * 2.0 >= canvas_extent { canvas_extent / 2.0 } else { center.clamp(half_extent, canvas_extent - half_extent) }
}

fn normalize_degrees(degrees: f64) -> f64 {
    let normalized = (degrees + 180.0).rem_euclid(360.0) - 180.0;
    if normalized == -180.0 && degrees > 0.0 { 180.0 } else { normalized }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn preview_drag_resize_and_rotation_stay_bounded() {
        let size = Size2::new(200.0, 100.0).expect("valid size");
        let mut transform = PreviewTransform::new(Point2 { x: 0.5, y: 0.5 }, size, 1.0, 1.0, 450.0).expect("valid transform");
        assert_eq!(transform.rotation_degrees(), 90.0);
        transform.resize_to(Size2::new(300.0, 200.0).expect("valid size"), true, ScaleBounds::default()).expect("resize");
        assert_eq!(transform.scale(), (1.5, 1.5));
        transform.move_to(Point2 { x: 1.5, y: -1.0 }).expect("clamped drag");
        transform.clamp_to_canvas(CanvasSize::new(1920, 1080).expect("valid canvas")).expect("clamped transform");
        assert!(transform.center().x < 1.0);
        assert!(transform.center().y > 0.0);
    }

    #[test]
    fn transforms_reject_non_finite_values_and_bound_extreme_resizes() {
        let size = Size2::new(20.0, 10.0).expect("valid size");
        assert!(PreviewTransform::new(Point2 { x: f64::NAN, y: 0.0 }, size, 1.0, 1.0, 0.0).is_err());
        let mut transform = PreviewTransform::new(Point2::default(), size, 1.0, 1.0, 0.0).expect("valid transform");
        transform.resize_by(f64::MAX, false, ScaleBounds::default()).expect("saturating bounded resize");
        assert_eq!(transform.scale(), (MAX_PREVIEW_SCALE, MAX_PREVIEW_SCALE));
        assert!(transform.resize_by(f64::NAN, true, ScaleBounds::default()).is_err());
    }
}
