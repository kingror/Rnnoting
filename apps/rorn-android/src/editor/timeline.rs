use rorn_project::ProjectView;
use rorn_time::{FrameRate, TICKS_PER_SECOND, Tick, TimeRange};
use serde::Serialize;

use super::{EditorModelError, EditorResult};

const MICROS_PER_SECOND: i128 = 1_000_000;
pub const MAX_PEAK_SAMPLES: usize = 200_000;
pub const MAX_SUGGESTED_PEAK_MARKERS: usize = 4_096;

/// Frame times on both sides of a cut for an onion-skin preview.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, uniffi::Record)]
pub struct GhostFramePair {
    pub before_time: Option<i64>,
    pub after_time: Option<i64>,
}

impl GhostFramePair {
    pub fn at_cut(cut_time: i64, frame_ticks: i64, timeline_duration: i64) -> EditorResult<Self> {
        if timeline_duration < 0 || cut_time < 0 || cut_time > timeline_duration || frame_ticks <= 0 {
            return Err(EditorModelError::Invalid("ghost frame cut"));
        }
        Ok(Self {
            before_time: cut_time.checked_sub(frame_ticks).filter(|time| *time >= 0),
            after_time: (cut_time < timeline_duration).then_some(cut_time),
        })
    }
}

/// A positive half-open timeline interval, stored in the project's exact tick timebase.
///
/// Millisecond and microsecond constructors are provided for platform APIs; conversion to
/// engine ticks is checked and bounded by the project's supported playhead.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct TimelineWindow {
    start: Tick,
    duration: Tick,
}

impl TimelineWindow {
    pub fn new(start: Tick, duration: Tick) -> EditorResult<Self> {
        if start.0 < 0 || duration.0 <= 0 {
            return Err(EditorModelError::Invalid("timeline window"));
        }
        let end = start.0.checked_add(duration.0).ok_or(EditorModelError::Overflow)?;
        if end > ProjectView::MAX_PLAYHEAD.0 {
            return Err(EditorModelError::OutOfBounds("timeline window"));
        }
        Ok(Self { start, duration })
    }

    pub fn from_microseconds(start_us: i64, duration_us: i64) -> EditorResult<Self> {
        if start_us < 0 || duration_us <= 0 {
            return Err(EditorModelError::Invalid("microsecond timeline window"));
        }
        let start = tick_from_microseconds(start_us)?;
        let duration = tick_from_microseconds(duration_us)?;
        Self::new(start, duration)
    }

    pub fn from_milliseconds(start_ms: i64, duration_ms: i64) -> EditorResult<Self> {
        let start_us = start_ms.checked_mul(1_000).ok_or(EditorModelError::Overflow)?;
        let duration_us = duration_ms.checked_mul(1_000).ok_or(EditorModelError::Overflow)?;
        Self::from_microseconds(start_us, duration_us)
    }

    pub fn from_frames(start_frame: u64, end_frame_exclusive: u64, rate: FrameRate) -> EditorResult<Self> {
        if end_frame_exclusive <= start_frame {
            return Err(EditorModelError::Invalid("frame range"));
        }
        let start_frame = i64::try_from(start_frame).map_err(|_| EditorModelError::Overflow)?;
        let end_frame = i64::try_from(end_frame_exclusive).map_err(|_| EditorModelError::Overflow)?;
        let rate = rate.sane();
        let start = rate.tick_of(start_frame);
        let end = rate.tick_of(end_frame);
        let duration = end.0.checked_sub(start.0).ok_or(EditorModelError::Overflow)?;
        Self::new(start, Tick(duration))
    }

    pub const fn start(self) -> Tick {
        self.start
    }

    pub const fn duration(self) -> Tick {
        self.duration
    }

    pub fn end(self) -> Tick {
        Tick(self.start.0 + self.duration.0)
    }

    pub fn start_microseconds(self) -> i64 {
        self.start.to_units_floor(1_000_000)
    }

    pub fn duration_microseconds(self) -> i64 {
        self.duration.to_units_floor(1_000_000)
    }

    pub fn as_time_range(self) -> TimeRange {
        TimeRange::new(self.start, self.duration)
    }

    /// Constrain an interval to a non-empty timeline duration.
    pub fn clamp_to(self, timeline_duration: Tick) -> EditorResult<Self> {
        if timeline_duration.0 <= 0 {
            return Err(EditorModelError::Invalid("timeline duration"));
        }
        let limit = timeline_duration.0.min(ProjectView::MAX_PLAYHEAD.0);
        let start = self.start.0.min(limit - 1);
        let duration = self.duration.0.min(limit - start);
        Self::new(Tick(start), Tick(duration))
    }

    /// Intersect this window with an absolute clip or timeline window.
    pub fn clamp_to_range(self, bounds: Self) -> EditorResult<Self> {
        let start = self.start.0.max(bounds.start.0);
        let end = self.end().0.min(bounds.end().0);
        let duration = end.checked_sub(start).ok_or(EditorModelError::Overflow)?;
        Self::new(Tick(start), Tick(duration))
    }

    pub fn overlaps(self, other: Self) -> bool {
        self.start < other.end() && other.start < self.end()
    }
}

pub(crate) fn tick_from_microseconds(microseconds: i64) -> EditorResult<Tick> {
    if microseconds < 0 {
        return Err(EditorModelError::Invalid("timestamp"));
    }
    let numerator = i128::from(microseconds)
        .checked_mul(i128::from(TICKS_PER_SECOND))
        .and_then(|value| value.checked_add(MICROS_PER_SECOND / 2))
        .ok_or(EditorModelError::Overflow)?;
    let ticks = numerator / MICROS_PER_SECOND;
    let ticks = i64::try_from(ticks).map_err(|_| EditorModelError::Overflow)?;
    if ticks > ProjectView::MAX_PLAYHEAD.0 {
        return Err(EditorModelError::OutOfBounds("timestamp"));
    }
    Ok(Tick(ticks))
}

/// Clamp a timeline timestamp in microseconds without converting it through floating point.
pub fn clamp_microseconds(time_us: i64, duration_us: i64) -> EditorResult<i64> {
    if duration_us < 0 {
        return Err(EditorModelError::Invalid("timeline duration"));
    }
    Ok(time_us.clamp(0, duration_us))
}

/// Return bounded, normalized local peak times (in timeline ticks) for audio-cut suggestions.
pub fn suggest_peak_markers(peaks: &[f32], duration_ticks: i64, minimum_spacing_ticks: i64, threshold: f32) -> EditorResult<Vec<i64>> {
    if duration_ticks <= 0 || duration_ticks > ProjectView::MAX_PLAYHEAD.0 || minimum_spacing_ticks <= 0 {
        return Err(EditorModelError::OutOfBounds("peak marker timing"));
    }
    if !threshold.is_finite() {
        return Err(EditorModelError::NonFinite("peak marker threshold"));
    }
    if !(0.0..=1.0).contains(&threshold) {
        return Err(EditorModelError::OutOfBounds("peak marker threshold"));
    }
    if peaks.len() > MAX_PEAK_SAMPLES {
        return Err(EditorModelError::OutOfBounds("peak sample count"));
    }
    if peaks.iter().any(|peak| !peak.is_finite()) {
        return Err(EditorModelError::NonFinite("audio peak"));
    }
    if peaks.iter().any(|peak| !(0.0..=1.0).contains(peak)) {
        return Err(EditorModelError::OutOfBounds("audio peak"));
    }
    if peaks.len() < 3 {
        return Ok(Vec::new());
    }

    let mut markers = Vec::with_capacity(peaks.len().saturating_div(8).min(MAX_SUGGESTED_PEAK_MARKERS));
    let mut strengths = Vec::with_capacity(markers.capacity());
    let last_index = i128::try_from(peaks.len() - 1).map_err(|_| EditorModelError::Overflow)?;
    for index in 1..peaks.len() - 1 {
        let value = peaks[index];
        if value < threshold || value < peaks[index - 1] || value < peaks[index + 1] || (value == peaks[index - 1] && value == peaks[index + 1]) {
            continue;
        }
        let index = i128::try_from(index).map_err(|_| EditorModelError::Overflow)?;
        let time = index.checked_mul(i128::from(duration_ticks)).ok_or(EditorModelError::Overflow)? / last_index;
        let time = i64::try_from(time).map_err(|_| EditorModelError::Overflow)?;
        if let Some(last) = markers.last().copied() {
            if time.saturating_sub(last) < minimum_spacing_ticks {
                if strengths.last().is_some_and(|strength| value > *strength) {
                    *markers.last_mut().ok_or(EditorModelError::Overflow)? = time;
                    *strengths.last_mut().ok_or(EditorModelError::Overflow)? = value;
                }
                continue;
            }
        }
        if markers.len() == MAX_SUGGESTED_PEAK_MARKERS {
            break;
        }
        markers.push(time);
        strengths.push(value);
    }
    Ok(markers)
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn time_windows_convert_clamp_and_intersect_safely() {
        let window = TimelineWindow::from_milliseconds(1_250, 2_000).expect("valid interval");
        assert_eq!(window.start_microseconds(), 1_250_000);
        assert_eq!(window.duration_microseconds(), 2_000_000);

        let clipped = window.clamp_to(Tick::from_seconds_f64(2.0)).expect("non-empty clipped interval");
        assert_eq!(clipped.start_microseconds(), 1_250_000);
        assert_eq!(clipped.duration_microseconds(), 750_000);
        assert!(window.overlaps(clipped));
        assert!(!window.overlaps(TimelineWindow::from_milliseconds(4_000, 500).expect("valid interval")));
    }

    #[test]
    fn invalid_and_overflowing_time_inputs_are_rejected() {
        assert!(TimelineWindow::from_microseconds(-1, 10).is_err());
        assert!(TimelineWindow::from_microseconds(0, 0).is_err());
        assert!(TimelineWindow::from_milliseconds(i64::MAX, 1).is_err());
        assert!(TimelineWindow::from_microseconds(i64::MAX, 1).is_err());
        assert_eq!(clamp_microseconds(-500, 1_000).expect("clamped"), 0);
        assert_eq!(clamp_microseconds(1_500, 1_000).expect("clamped"), 1_000);
    }

    #[test]
    fn absolute_windows_intersect_clip_bounds_without_overflow() {
        let effect = TimelineWindow::from_milliseconds(900, 1_000).expect("effect window");
        let clip = TimelineWindow::from_milliseconds(1_000, 500).expect("clip window");
        let visible = effect.clamp_to_range(clip).expect("overlap");
        assert_eq!(visible.start_microseconds(), 1_000_000);
        assert_eq!(visible.duration_microseconds(), 500_000);
        assert!(effect.clamp_to_range(TimelineWindow::from_milliseconds(2_000, 100).expect("disjoint window")).is_err());
    }

    #[test]
    fn frame_windows_use_the_sequence_frame_rate() {
        let interval = TimelineWindow::from_frames(30, 60, FrameRate::FPS_30).expect("valid frames");
        assert_eq!(interval.start_microseconds(), 1_000_000);
        assert_eq!(interval.duration_microseconds(), 1_000_000);
        assert!(TimelineWindow::from_frames(60, 30, FrameRate::FPS_30).is_err());
    }

    #[test]
    fn ghost_frames_and_peak_markers_are_bounded_and_frame_independent() {
        let pair = GhostFramePair::at_cut(100, 10, 200).expect("interior cut");
        assert_eq!((pair.before_time, pair.after_time), (Some(90), Some(100)));
        assert_eq!(GhostFramePair::at_cut(0, 10, 200).expect("start cut").before_time, None);
        assert_eq!(GhostFramePair::at_cut(200, 10, 200).expect("end cut").after_time, None);
        assert!(GhostFramePair::at_cut(i64::MAX, 1, i64::MAX - 1).is_err());

        let peaks = [0.1, 0.2, 0.9, 0.3, 0.1, 0.8, 0.2];
        assert_eq!(suggest_peak_markers(&peaks, 600, 150, 0.7).expect("suggestions"), [200, 500]);
        assert!(suggest_peak_markers(&[0.0, f32::NAN, 1.0], 600, 10, 0.5).is_err());
        assert!(suggest_peak_markers(&peaks, 0, 10, 0.5).is_err());
        assert!(suggest_peak_markers(&peaks, 600, 10, f32::INFINITY).is_err());
    }
}
