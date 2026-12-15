use serde::{Deserialize, Serialize};

use super::transform::PreviewTransform;
use super::{EditorModelError, EditorResult, TimelineWindow};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum BuiltinCreatorGif {
    YoutubeSubscribe,
    BellReminder,
    LikeShare,
    ReactionArrow,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct BuiltinGifPreset {
    pub id: BuiltinCreatorGif,
    pub resource_key: &'static str,
    pub display_name: &'static str,
}

/// Stable keys for app-bundled creator GIF resources. The Android resource layer supplies the
/// actual animation bytes; this model deliberately does not parse or duplicate asset loading.
pub const BUILTIN_CREATOR_GIFS: [BuiltinGifPreset; 4] = [
    BuiltinGifPreset { id: BuiltinCreatorGif::YoutubeSubscribe, resource_key: "creator_gif_subscribe", display_name: "Subscribe" },
    BuiltinGifPreset { id: BuiltinCreatorGif::BellReminder, resource_key: "creator_gif_bell", display_name: "Bell reminder" },
    BuiltinGifPreset { id: BuiltinCreatorGif::LikeShare, resource_key: "creator_gif_like_share", display_name: "Like and share" },
    BuiltinGifPreset { id: BuiltinCreatorGif::ReactionArrow, resource_key: "creator_gif_reaction_arrow", display_name: "Reaction arrow" },
];

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum GifAssetRef {
    BuiltIn(BuiltinCreatorGif),
    ImportedMedia(u64),
}

impl GifAssetRef {
    pub fn validate(self) -> EditorResult<Self> {
        if matches!(self, Self::ImportedMedia(0)) {
            return Err(EditorModelError::Invalid("imported GIF media id"));
        }
        Ok(self)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum GifLoopBehavior {
    Loop,
    Once,
    PingPong,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct GifOverlay {
    pub asset: GifAssetRef,
    pub transform: PreviewTransform,
    pub timeline: TimelineWindow,
    pub loop_behavior: GifLoopBehavior,
    playback_speed: f32,
}

impl GifOverlay {
    pub fn new(
        asset: GifAssetRef,
        transform: PreviewTransform,
        timeline: TimelineWindow,
        loop_behavior: GifLoopBehavior,
        playback_speed: f32,
    ) -> EditorResult<Self> {
        asset.validate()?;
        if !playback_speed.is_finite() {
            return Err(EditorModelError::NonFinite("GIF playback speed"));
        }
        if playback_speed <= 0.0 {
            return Err(EditorModelError::OutOfBounds("GIF playback speed"));
        }
        Ok(Self { asset, transform, timeline, loop_behavior, playback_speed: playback_speed.clamp(0.1, 4.0) })
    }

    pub fn validate(self) -> EditorResult<Self> {
        self.asset.validate()?;
        if !self.playback_speed.is_finite() {
            return Err(EditorModelError::NonFinite("GIF playback speed"));
        }
        if !(0.1..=4.0).contains(&self.playback_speed) {
            return Err(EditorModelError::OutOfBounds("GIF playback speed"));
        }
        Ok(self)
    }

    pub const fn playback_speed(self) -> f32 {
        self.playback_speed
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
    fn built_in_creator_gifs_and_external_gif_placements_are_supported() {
        assert_eq!(BUILTIN_CREATOR_GIFS.len(), 4);
        assert_eq!(BUILTIN_CREATOR_GIFS[0].id, BuiltinCreatorGif::YoutubeSubscribe);
        let transform = PreviewTransform::new(Point2 { x: 0.3, y: 0.8 }, Size2::new(320.0, 180.0).expect("size"), 0.5, 0.5, 0.0).expect("transform");
        let timeline = TimelineWindow::from_milliseconds(2_000, 3_000).expect("timeline");
        let gif = GifOverlay::new(GifAssetRef::BuiltIn(BuiltinCreatorGif::YoutubeSubscribe), transform, timeline, GifLoopBehavior::Loop, 2.0).expect("overlay");
        assert_eq!(gif.timeline.start_microseconds(), 2_000_000);
        assert_eq!(gif.playback_speed(), 2.0);
    }

    #[test]
    fn gif_speed_and_media_references_are_validated_or_bounded() {
        assert!(GifAssetRef::ImportedMedia(0).validate().is_err());
        let transform = PreviewTransform::new(Point2::default(), Size2::new(100.0, 100.0).expect("size"), 1.0, 1.0, 0.0).expect("transform");
        let timeline = TimelineWindow::from_milliseconds(0, 500).expect("timeline");
        let fast = GifOverlay::new(GifAssetRef::ImportedMedia(7), transform, timeline, GifLoopBehavior::Once, 20.0).expect("bounded speed");
        assert_eq!(fast.playback_speed(), 4.0);
        assert!(GifOverlay::new(GifAssetRef::ImportedMedia(7), transform, timeline, GifLoopBehavior::Once, 0.0).is_err());
    }
}
