use rorn_time::{FrameRate, Tick};
use serde::{Deserialize, Serialize};

use super::{EditorModelError, EditorResult};

pub const MAX_STUTTER_REPEATS: u32 = 128;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct FrameWindow {
    start: u64,
    end_exclusive: u64,
}

impl FrameWindow {
    pub fn new(start: u64, end_exclusive: u64) -> EditorResult<Self> {
        if end_exclusive <= start || end_exclusive > i64::MAX as u64 {
            return Err(EditorModelError::OutOfBounds("source frame window"));
        }
        Ok(Self { start, end_exclusive })
    }

    pub const fn start(self) -> u64 {
        self.start
    }

    pub const fn end_exclusive(self) -> u64 {
        self.end_exclusive
    }

    pub const fn frame_count(self) -> u64 {
        self.end_exclusive - self.start
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct StutterConfig {
    pub repeat_count: u32,
    pub step_frames: u32,
    pub window_frames: u32,
}

impl StutterConfig {
    pub fn new(repeat_count: u32, step_frames: u32, window_frames: u32) -> EditorResult<Self> {
        if !(2..=MAX_STUTTER_REPEATS).contains(&repeat_count) || step_frames == 0 || window_frames == 0 {
            return Err(EditorModelError::OutOfBounds("stutter settings"));
        }
        Ok(Self { repeat_count, step_frames, window_frames })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum LoopGeneratorMode {
    Boomerang,
    Stutter(StutterConfig),
}

/// Source-bounded reverse and rhythmic-repeat configuration. Output frames map to source frames
/// on demand, so a long loop does not allocate an index table.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct LoopGeneratorConfig {
    source: FrameWindow,
    mode: LoopGeneratorMode,
}

impl LoopGeneratorConfig {
    pub fn new(source: FrameWindow, mode: LoopGeneratorMode) -> EditorResult<Self> {
        if let LoopGeneratorMode::Stutter(settings) = mode {
            let settings = StutterConfig::new(settings.repeat_count, settings.step_frames, settings.window_frames)?;
            let last_repeat = u64::from(settings.repeat_count - 1).checked_mul(u64::from(settings.step_frames)).ok_or(EditorModelError::Overflow)?;
            let last_in_window = u64::from(settings.window_frames - 1);
            let last_source_offset = last_repeat.checked_add(last_in_window).ok_or(EditorModelError::Overflow)?;
            if settings.window_frames as u64 > source.frame_count() || last_source_offset >= source.frame_count() {
                return Err(EditorModelError::OutOfBounds("stutter source window"));
            }
        }
        Ok(Self { source, mode })
    }

    pub const fn source(self) -> FrameWindow {
        self.source
    }

    pub const fn mode(self) -> LoopGeneratorMode {
        self.mode
    }

    pub fn output_frame_count(self) -> EditorResult<u64> {
        match self.mode {
            LoopGeneratorMode::Boomerang => self.source.frame_count().checked_mul(2).and_then(|count| count.checked_sub(1)).ok_or(EditorModelError::Overflow),
            LoopGeneratorMode::Stutter(settings) => {
                u64::from(settings.repeat_count).checked_mul(u64::from(settings.window_frames)).ok_or(EditorModelError::Overflow)
            }
        }
    }

    pub fn source_frame_at(self, output_frame: u64) -> EditorResult<Option<u64>> {
        if output_frame >= self.output_frame_count()? {
            return Ok(None);
        }
        let source_len = self.source.frame_count();
        let relative = match self.mode {
            LoopGeneratorMode::Boomerang if output_frame < source_len => output_frame,
            LoopGeneratorMode::Boomerang => {
                source_len.checked_mul(2).and_then(|count| count.checked_sub(2 + output_frame)).ok_or(EditorModelError::Overflow)?
            }
            LoopGeneratorMode::Stutter(settings) => {
                let window = u64::from(settings.window_frames);
                let repeat = output_frame / window;
                let within_repeat = output_frame % window;
                repeat.checked_mul(u64::from(settings.step_frames)).and_then(|offset| offset.checked_add(within_repeat)).ok_or(EditorModelError::Overflow)?
            }
        };
        let frame = self.source.start.checked_add(relative).ok_or(EditorModelError::Overflow)?;
        if frame >= self.source.end_exclusive {
            return Err(EditorModelError::OutOfBounds("generated source frame"));
        }
        Ok(Some(frame))
    }

    pub fn timestamp_at(self, output_frame: u64, rate: FrameRate) -> EditorResult<Option<Tick>> {
        let Some(source_frame) = self.source_frame_at(output_frame)? else {
            return Ok(None);
        };
        let frame = i64::try_from(source_frame).map_err(|_| EditorModelError::Overflow)?;
        let time = rate.sane().tick_of(frame);
        if time.0 < 0 || time.0 > rorn_project::ProjectView::MAX_PLAYHEAD.0 {
            return Err(EditorModelError::OutOfBounds("generated frame timestamp"));
        }
        Ok(Some(time))
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn boomerang_maps_forward_then_reverse_without_repeating_the_end_frame() {
        let source = FrameWindow::new(10, 14).expect("valid source");
        let config = LoopGeneratorConfig::new(source, LoopGeneratorMode::Boomerang).expect("valid boomerang");
        let mapped: Vec<_> =
            (0..config.output_frame_count().expect("frame count")).filter_map(|index| config.source_frame_at(index).expect("mapped frame")).collect();
        assert_eq!(mapped, [10, 11, 12, 13, 12, 11, 10]);
        assert_eq!(config.source_frame_at(7).expect("past end"), None);
        assert_eq!(config.timestamp_at(1, FrameRate::FPS_30).expect("timestamp"), Some(FrameRate::FPS_30.tick_of(11)));
    }

    #[test]
    fn stutter_repeats_a_bounded_window_at_each_step() {
        let source = FrameWindow::new(0, 20).expect("valid source");
        let settings = StutterConfig::new(3, 5, 2).expect("valid stutter");
        let config = LoopGeneratorConfig::new(source, LoopGeneratorMode::Stutter(settings)).expect("valid source window");
        let mapped: Vec<_> =
            (0..config.output_frame_count().expect("frame count")).filter_map(|index| config.source_frame_at(index).expect("mapped frame")).collect();
        assert_eq!(mapped, [0, 1, 5, 6, 10, 11]);
    }

    #[test]
    fn bad_stutter_bounds_and_frame_ranges_return_errors() {
        assert!(FrameWindow::new(5, 5).is_err());
        assert!(StutterConfig::new(1, 0, 0).is_err());
        let source = FrameWindow::new(0, 5).expect("valid source");
        let settings = StutterConfig::new(3, 3, 2).expect("well-formed settings");
        assert!(LoopGeneratorConfig::new(source, LoopGeneratorMode::Stutter(settings)).is_err());
    }
}
