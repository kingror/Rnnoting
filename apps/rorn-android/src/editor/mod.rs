//! Validated, platform-independent editor models and calculations.
//!
//! These types describe edits and preview state. Media decoding, effect execution, project
//! mutation, and rendering remain in the existing engine and platform adapters.

mod audio_control;
mod audio_scrub;
mod blur;
mod contact_sheet;
mod error;
mod gif_overlay;
mod look;
mod loop_generator;
mod neon;
mod preview_guides;
mod settings;
mod snapshot;
mod text_overlay;
mod timeline;
mod transform;
mod video_audio;

pub use audio_control::*;
pub use audio_scrub::*;
pub use blur::*;
pub use contact_sheet::*;
pub use error::{EditorModelError, EditorResult};
pub use gif_overlay::*;
pub use look::*;
pub use loop_generator::*;
pub use neon::*;
pub use preview_guides::*;
pub use settings::*;
pub use snapshot::*;
pub use text_overlay::*;
pub use timeline::*;
pub use transform::*;
pub use video_audio::*;
