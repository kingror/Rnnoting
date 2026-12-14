use rorn_time::{FrameRate, Tick};
use serde::Serialize;

use super::{EditorModelError, EditorResult};

pub const MIN_LINEAR_GAIN: f64 = 0.0;
pub const MAX_LINEAR_GAIN: f64 = 2.0;
pub const SILENCE_FLOOR_DB: f64 = -287.5;
const MIN_AUDIBLE_LINEAR_GAIN: f64 = 0.001;
const MAX_LINEAR_GAIN_DB: f64 = 6.020_599_913_279_624;

/// Non-destructive gain and mute state for a clip or track. Gain changes are applied by the
/// existing audio effect/track mixer paths; the imported media metadata is not modified.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct AudioVolumeState {
    linear_gain: f64,
    muted: bool,
}

impl AudioVolumeState {
    pub fn new(linear_gain: f64, muted: bool) -> EditorResult<Self> {
        Ok(Self { linear_gain: clamp_linear_gain(linear_gain)?, muted })
    }

    pub const fn linear_gain(self) -> f64 {
        self.linear_gain
    }

    pub fn decibels(self) -> f64 {
        if self.linear_gain <= MIN_AUDIBLE_LINEAR_GAIN { SILENCE_FLOOR_DB } else { 20.0 * self.linear_gain.log10() }
    }

    pub const fn muted(self) -> bool {
        self.muted
    }

    pub fn effective_linear_gain(self) -> f64 {
        if self.muted { MIN_LINEAR_GAIN } else { self.linear_gain }
    }

    pub fn with_gain(self, linear_gain: f64) -> EditorResult<Self> {
        Self::new(linear_gain, self.muted)
    }

    pub const fn with_muted(self, muted: bool) -> Self {
        Self { muted, ..self }
    }
}

/// Clamp finite gain to 0–2×. Positive and negative infinity clamp to their nearest limit;
/// NaN is rejected because it has no meaningful ordering.
pub fn clamp_linear_gain(gain: f64) -> EditorResult<f64> {
    if gain.is_nan() {
        return Err(EditorModelError::NonFinite("audio gain"));
    }
    Ok(gain.clamp(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN))
}

/// Convert linear amplitude gain to dB using the engine's silent floor.
pub fn linear_gain_to_db(gain: f64) -> EditorResult<f64> {
    let gain = clamp_linear_gain(gain)?;
    if gain <= MIN_AUDIBLE_LINEAR_GAIN { Ok(SILENCE_FLOOR_DB) } else { Ok((20.0 * gain.log10()).clamp(SILENCE_FLOOR_DB, MAX_LINEAR_GAIN_DB)) }
}

/// Convert dB to bounded linear gain. The engine's silence floor maps to exactly zero.
pub fn decibels_to_linear_gain(decibels: f64) -> EditorResult<f64> {
    if decibels.is_nan() {
        return Err(EditorModelError::NonFinite("audio level"));
    }
    let decibels = decibels.clamp(SILENCE_FLOOR_DB, MAX_LINEAR_GAIN_DB);
    if decibels <= SILENCE_FLOOR_DB + 0.5 { Ok(MIN_LINEAR_GAIN) } else { Ok((10.0_f64.powf(decibels / 20.0)).clamp(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN)) }
}

/// Frame-snapped fades bounded to a clip. When requested fades overlap, they are split evenly
/// across the clip, matching the editor's existing fade behavior.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct FadeDurations {
    fade_in: Tick,
    fade_out: Tick,
}

impl FadeDurations {
    pub fn clamp(duration: Tick, fade_in: i64, fade_out: i64, rate: FrameRate) -> EditorResult<Self> {
        if duration.0 <= 0 || duration.0 > rorn_project::ProjectView::MAX_PLAYHEAD.0 {
            return Err(EditorModelError::OutOfBounds("fade clip duration"));
        }
        let snap = |ticks: i64| rate.sane().snap(Tick(ticks.clamp(0, duration.0)));
        let (mut fade_in, mut fade_out) = (snap(fade_in), snap(fade_out));
        let combined = i128::from(fade_in.0) + i128::from(fade_out.0);
        if combined > i128::from(duration.0) {
            fade_in = Tick(duration.0 / 2);
            fade_out = Tick(duration.0 - fade_in.0);
        }
        Ok(Self { fade_in, fade_out })
    }

    pub const fn fade_in(self) -> Tick {
        self.fade_in
    }

    pub const fn fade_out(self) -> Tick {
        self.fade_out
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn clip_and_track_gain_conversions_clamp_and_preserve_mute_separately() {
        let volume = AudioVolumeState::new(1.5, false).expect("valid gain");
        assert!((volume.decibels() - 3.521_825_181_113_624).abs() < 1e-10);
        assert!((decibels_to_linear_gain(volume.decibels()).expect("linear gain") - 1.5).abs() < 1e-10);
        assert_eq!(volume.with_muted(true).effective_linear_gain(), 0.0);
        assert_eq!(volume.with_muted(true).linear_gain(), 1.5);
        assert_eq!(clamp_linear_gain(f64::INFINITY).expect("clamped"), MAX_LINEAR_GAIN);
        assert_eq!(clamp_linear_gain(f64::NEG_INFINITY).expect("clamped"), MIN_LINEAR_GAIN);
        assert_eq!(linear_gain_to_db(0.0).expect("silence"), SILENCE_FLOOR_DB);
        assert_eq!(decibels_to_linear_gain(SILENCE_FLOOR_DB).expect("silence"), 0.0);
        assert!(AudioVolumeState::new(f64::NAN, false).is_err());
        assert!(decibels_to_linear_gain(f64::NAN).is_err());
    }

    #[test]
    fn fade_durations_snap_clamp_and_fit_inside_the_clip() {
        let rate = FrameRate::FPS_30;
        let duration = rate.tick_of(30);
        let fades = FadeDurations::clamp(duration, -1, i64::MAX, rate).expect("bounded fades");
        assert_eq!(fades.fade_in(), Tick::ZERO);
        assert!(fades.fade_out() <= duration);
        let overlapping = FadeDurations::clamp(duration, duration.0, duration.0, rate).expect("bounded overlap");
        assert_eq!(overlapping.fade_in().0 + overlapping.fade_out().0, duration.0);
        assert!(FadeDurations::clamp(Tick::ZERO, 0, 0, rate).is_err());
    }
}
