use serde::{Deserialize, Serialize};

use super::transform::PreviewTransform;
use super::{EditorModelError, EditorResult, TimelineWindow};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Rgba8 {
    pub red: u8,
    pub green: u8,
    pub blue: u8,
    pub alpha: u8,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum TextAlignment {
    Left,
    Center,
    Right,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum TextLayerKind {
    Text,
    Title,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct TextEffects {
    pub stroke_color: Rgba8,
    pub stroke_width_px: f32,
    pub shadow_color: Rgba8,
    pub shadow_blur_px: f32,
    pub shadow_offset_x_px: f32,
    pub shadow_offset_y_px: f32,
}

impl Default for TextEffects {
    fn default() -> Self {
        Self {
            stroke_color: Rgba8 { red: 0, green: 0, blue: 0, alpha: 255 },
            stroke_width_px: 0.0,
            shadow_color: Rgba8 { red: 0, green: 0, blue: 0, alpha: 180 },
            shadow_blur_px: 0.0,
            shadow_offset_x_px: 0.0,
            shadow_offset_y_px: 0.0,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct TitleStyle {
    pub color: Rgba8,
    pub font_size_px: f32,
    pub font_weight: u16,
    pub alignment: TextAlignment,
    pub effects: TextEffects,
}

impl Default for TitleStyle {
    fn default() -> Self {
        Self {
            color: Rgba8 { red: 255, green: 255, blue: 255, alpha: 255 },
            font_size_px: 48.0,
            font_weight: 700,
            alignment: TextAlignment::Center,
            effects: TextEffects::default(),
        }
    }
}

impl TitleStyle {
    pub fn validate(self) -> EditorResult<Self> {
        let effect_values = [self.effects.stroke_width_px, self.effects.shadow_blur_px, self.effects.shadow_offset_x_px, self.effects.shadow_offset_y_px];
        if !self.font_size_px.is_finite() || effect_values.iter().any(|value| !value.is_finite()) {
            return Err(EditorModelError::NonFinite("text style"));
        }
        if !(4.0..=512.0).contains(&self.font_size_px)
            || !(100..=900).contains(&self.font_weight)
            || !(0.0..=32.0).contains(&self.effects.stroke_width_px)
            || !(0.0..=64.0).contains(&self.effects.shadow_blur_px)
            || !(-512.0..=512.0).contains(&self.effects.shadow_offset_x_px)
            || !(-512.0..=512.0).contains(&self.effects.shadow_offset_y_px)
        {
            return Err(EditorModelError::OutOfBounds("text style"));
        }
        Ok(self)
    }
}

#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct TextOverlay {
    pub kind: TextLayerKind,
    pub text: String,
    pub style: TitleStyle,
    pub transform: PreviewTransform,
    pub timeline: TimelineWindow,
}

impl TextOverlay {
    pub fn new(kind: TextLayerKind, text: String, style: TitleStyle, transform: PreviewTransform, timeline: TimelineWindow) -> EditorResult<Self> {
        if text.trim().is_empty() || text.len() > 16_384 {
            return Err(EditorModelError::OutOfBounds("overlay text"));
        }
        Ok(Self { kind, text, style: style.validate()?, transform, timeline })
    }

    pub fn validate(self) -> EditorResult<Self> {
        Self::new(self.kind, self.text, self.style, self.transform, self.timeline)
    }

    pub fn set_text(&mut self, text: String) -> EditorResult<()> {
        if text.trim().is_empty() || text.len() > 16_384 {
            return Err(EditorModelError::OutOfBounds("overlay text"));
        }
        self.text = text;
        Ok(())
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
    fn title_text_has_shared_drag_resize_and_timeline_semantics() {
        let transform = PreviewTransform::new(Point2 { x: 0.5, y: 0.2 }, Size2::new(500.0, 100.0).expect("size"), 1.0, 1.0, 0.0).expect("transform");
        let timeline = TimelineWindow::from_milliseconds(1_000, 2_500).expect("timeline");
        let mut title = TextOverlay::new(TextLayerKind::Title, "RORN Studio".to_owned(), TitleStyle::default(), transform, timeline).expect("title");
        assert_eq!(title.timeline.duration_microseconds(), 2_500_000);
        title.transform.move_to(Point2 { x: 0.8, y: 0.9 }).expect("drag title");
        title.transform.resize_by(1.5, true, Default::default()).expect("resize title");
        assert_eq!(title.transform.center(), Point2 { x: 0.8, y: 0.9 });
        assert_eq!(title.transform.scale(), (1.5, 1.5));
    }

    #[test]
    fn text_rejects_empty_content_and_unsafe_typography() {
        assert!(TitleStyle { font_size_px: f32::NAN, ..TitleStyle::default() }.validate().is_err());
        let transform = PreviewTransform::new(Point2::default(), Size2::new(50.0, 50.0).expect("size"), 1.0, 1.0, 0.0).expect("transform");
        let timeline = TimelineWindow::from_milliseconds(0, 100).expect("timeline");
        assert!(TextOverlay::new(TextLayerKind::Text, " ".to_owned(), TitleStyle::default(), transform, timeline).is_err());
    }
}
