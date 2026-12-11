//! Track-level compositing helpers for mobile PiP overlays.

use rorn_project::TrackBlendMode;

use crate::Blend;

pub fn track_blend(mode: TrackBlendMode) -> Blend {
    match mode {
        TrackBlendMode::Add => Blend::LinearDodge,
        TrackBlendMode::Multiply => Blend::Multiply,
        TrackBlendMode::Screen => Blend::Screen,
        TrackBlendMode::Overlay => Blend::Overlay,
        TrackBlendMode::Darken => Blend::Darken,
        TrackBlendMode::Lighten => Blend::Lighten,
        TrackBlendMode::Normal => Blend::Normal,
    }
}
