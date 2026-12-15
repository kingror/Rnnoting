use rorn_time::{FrameRate, Tick};
use serde::{Deserialize, Serialize};

use super::timeline::tick_from_microseconds;
use super::transform::CanvasSize;
use super::{EditorModelError, EditorResult};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct SnapshotId(u64);

impl SnapshotId {
    pub fn new(value: u64) -> EditorResult<Self> {
        if value == 0 {
            return Err(EditorModelError::Invalid("snapshot id"));
        }
        Ok(Self(value))
    }

    pub const fn get(self) -> u64 {
        self.0
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct FrameSnapshotRequest {
    pub sequence_id: u64,
    pub revision: u64,
    pub frame_number: i64,
    pub frame_time: Tick,
    pub output_size: CanvasSize,
}

impl FrameSnapshotRequest {
    pub fn new(sequence_id: u64, revision: u64, playhead_us: i64, rate: FrameRate, output_size: CanvasSize) -> EditorResult<Self> {
        if sequence_id == 0 {
            return Err(EditorModelError::Invalid("sequence id"));
        }
        let requested = tick_from_microseconds(playhead_us)?;
        let rate = rate.sane();
        let frame_number = rate.frame_at(requested).max(0);
        let frame_time = rate.tick_of(frame_number);
        if frame_time.0 > rorn_project::ProjectView::MAX_PLAYHEAD.0 {
            return Err(EditorModelError::OutOfBounds("snapshot frame"));
        }
        Ok(Self { sequence_id, revision, frame_number, frame_time, output_size: CanvasSize::new(output_size.width, output_size.height)? })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct SnapshotMetadata {
    pub id: SnapshotId,
    pub sequence_id: u64,
    pub revision: u64,
    pub captured_at_unix_ms: u64,
    pub frame_time: Tick,
    pub clip_count: u32,
    pub timeline_duration: Tick,
}

impl SnapshotMetadata {
    pub fn new(
        id: SnapshotId,
        sequence_id: u64,
        revision: u64,
        captured_at_unix_ms: u64,
        frame_time: Tick,
        clip_count: u32,
        timeline_duration: Tick,
    ) -> EditorResult<Self> {
        if sequence_id == 0 || frame_time.0 < 0 || timeline_duration.0 <= 0 || frame_time > timeline_duration {
            return Err(EditorModelError::OutOfBounds("snapshot metadata"));
        }
        if timeline_duration.0 > rorn_project::ProjectView::MAX_PLAYHEAD.0 {
            return Err(EditorModelError::OutOfBounds("snapshot duration"));
        }
        Ok(Self { id, sequence_id, revision, captured_at_unix_ms, frame_time, clip_count, timeline_duration })
    }

    pub fn validate(self) -> EditorResult<Self> {
        Self::new(self.id, self.sequence_id, self.revision, self.captured_at_unix_ms, self.frame_time, self.clip_count, self.timeline_duration)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum ComparisonMode {
    SideBySide,
    Split,
    Overlay,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct ComparisonState {
    mode: ComparisonMode,
    split_position: f32,
    overlay_opacity: f32,
}

impl ComparisonState {
    pub fn new(mode: ComparisonMode, split_position: f32, overlay_opacity: f32) -> EditorResult<Self> {
        if !split_position.is_finite() || !overlay_opacity.is_finite() {
            return Err(EditorModelError::NonFinite("snapshot comparison"));
        }
        Ok(Self { mode, split_position: split_position.clamp(0.0, 1.0), overlay_opacity: overlay_opacity.clamp(0.0, 1.0) })
    }

    pub const fn mode(self) -> ComparisonMode {
        self.mode
    }

    pub const fn split_position(self) -> f32 {
        self.split_position
    }

    pub const fn overlay_opacity(self) -> f32 {
        self.overlay_opacity
    }

    pub fn set_split_position(&mut self, value: f32) -> EditorResult<()> {
        if !value.is_finite() {
            return Err(EditorModelError::NonFinite("split position"));
        }
        self.split_position = value.clamp(0.0, 1.0);
        Ok(())
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct SnapshotComparison {
    pub before: SnapshotId,
    pub after: SnapshotId,
    pub state: ComparisonState,
}

impl SnapshotComparison {
    pub fn new(before: SnapshotId, after: SnapshotId, state: ComparisonState) -> EditorResult<Self> {
        if before == after {
            return Err(EditorModelError::Invalid("snapshot comparison pair"));
        }
        Ok(Self { before, after, state })
    }

    pub fn validate(self) -> EditorResult<Self> {
        Self::new(self.before, self.after, self.state)
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn snapshot_request_snaps_to_a_valid_frame_and_comparison_clamps_controls() {
        let request = FrameSnapshotRequest::new(1, 5, 1_045_000, FrameRate::FPS_30, CanvasSize::new(1920, 1080).expect("canvas")).expect("snapshot request");
        assert_eq!(request.frame_number, 31);
        assert_eq!(request.frame_time, FrameRate::FPS_30.tick_of(31));

        let before = SnapshotId::new(1).expect("snapshot id");
        let after = SnapshotId::new(2).expect("snapshot id");
        let state = ComparisonState::new(ComparisonMode::Split, 2.0, -1.0).expect("comparison");
        assert_eq!(state.split_position(), 1.0);
        assert_eq!(state.overlay_opacity(), 0.0);
        assert!(SnapshotComparison::new(before, after, state).is_ok());
        assert!(SnapshotComparison::new(before, before, state).is_err());
    }

    #[test]
    fn snapshot_metadata_and_nan_comparison_inputs_are_checked() {
        let id = SnapshotId::new(1).expect("snapshot id");
        assert!(SnapshotId::new(0).is_err());
        assert!(SnapshotMetadata::new(id, 1, 1, 0, Tick(0), 2, Tick(0)).is_err());
        assert!(ComparisonState::new(ComparisonMode::Overlay, f32::NAN, 1.0).is_err());
        assert!(FrameSnapshotRequest::new(0, 1, 0, FrameRate::FPS_30, CanvasSize::new(1, 1).expect("canvas")).is_err());
    }
}
