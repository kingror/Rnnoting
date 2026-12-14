use rorn_time::{FrameRate, Tick};
use serde::{Deserialize, Serialize};

use super::timeline::tick_from_microseconds;
use super::{EditorModelError, EditorResult};

pub const MAX_SCRUB_BUCKETS: usize = 1_000_000;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum AudioScrubMode {
    Trimming,
    Alignment,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ScrubTimecode {
    pub hours: u64,
    pub minutes: u8,
    pub seconds: u8,
    pub milliseconds: u16,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct AudioScrubState {
    mode: AudioScrubMode,
    duration_us: i64,
    playhead_us: i64,
}

impl AudioScrubState {
    pub fn new(mode: AudioScrubMode, duration_us: i64) -> EditorResult<Self> {
        if duration_us <= 0 {
            return Err(EditorModelError::Invalid("audio duration"));
        }
        tick_from_microseconds(duration_us)?;
        Ok(Self { mode, duration_us, playhead_us: 0 })
    }

    pub const fn mode(self) -> AudioScrubMode {
        self.mode
    }

    pub const fn duration_microseconds(self) -> i64 {
        self.duration_us
    }

    pub const fn playhead_microseconds(self) -> i64 {
        self.playhead_us
    }

    pub fn seek_microseconds(&mut self, requested_us: i64) -> i64 {
        self.playhead_us = requested_us.clamp(0, self.duration_us);
        self.playhead_us
    }

    pub fn seek_from_waveform(&mut self, x: f64, width: f64) -> EditorResult<i64> {
        if !x.is_finite() || !width.is_finite() {
            return Err(EditorModelError::NonFinite("waveform seek position"));
        }
        if width <= 0.0 {
            return Err(EditorModelError::Invalid("waveform width"));
        }
        let normalized = (x / width).clamp(0.0, 1.0);
        let time = (normalized * self.duration_us as f64).round() as i64;
        Ok(self.seek_microseconds(time))
    }

    pub fn waveform_bucket(&self, time_us: i64, bucket_count: usize) -> EditorResult<usize> {
        if bucket_count == 0 || bucket_count > MAX_SCRUB_BUCKETS {
            return Err(EditorModelError::OutOfBounds("waveform bucket count"));
        }
        let time = time_us.clamp(0, self.duration_us) as u128;
        let scaled = time.checked_mul(bucket_count as u128).ok_or(EditorModelError::Overflow)?;
        Ok(((scaled / self.duration_us as u128) as usize).min(bucket_count - 1))
    }

    pub fn time_at_waveform_bucket(&self, bucket: usize, bucket_count: usize) -> EditorResult<i64> {
        if bucket_count == 0 || bucket_count > MAX_SCRUB_BUCKETS || bucket >= bucket_count {
            return Err(EditorModelError::OutOfBounds("waveform bucket"));
        }
        let time = (bucket as u128).checked_mul(self.duration_us as u128).ok_or(EditorModelError::Overflow)? / bucket_count as u128;
        i64::try_from(time).map_err(|_| EditorModelError::Overflow)
    }

    pub fn timecode(&self) -> EditorResult<ScrubTimecode> {
        ScrubTimecode::from_microseconds(self.playhead_us)
    }

    pub fn playhead_tick(&self) -> EditorResult<Tick> {
        tick_from_microseconds(self.playhead_us)
    }
}

impl ScrubTimecode {
    pub fn from_microseconds(time_us: i64) -> EditorResult<Self> {
        if time_us < 0 {
            return Err(EditorModelError::Invalid("scrub timecode"));
        }
        let total_ms = (time_us as u64) / 1_000;
        let hours = total_ms / 3_600_000;
        let minutes = ((total_ms / 60_000) % 60) as u8;
        let seconds = ((total_ms / 1_000) % 60) as u8;
        let milliseconds = (total_ms % 1_000) as u16;
        Ok(Self { hours, minutes, seconds, milliseconds })
    }

    pub fn frame_number(self, rate: FrameRate) -> EditorResult<i64> {
        let hours_ms = self.hours.checked_mul(3_600_000).ok_or(EditorModelError::Overflow)?;
        let minutes_ms = u64::from(self.minutes).checked_mul(60_000).ok_or(EditorModelError::Overflow)?;
        let seconds_ms = u64::from(self.seconds).checked_mul(1_000).ok_or(EditorModelError::Overflow)?;
        let total_ms = hours_ms
            .checked_add(minutes_ms)
            .and_then(|value| value.checked_add(seconds_ms))
            .and_then(|value| value.checked_add(u64::from(self.milliseconds)))
            .ok_or(EditorModelError::Overflow)?;
        let total_us = i64::try_from(total_ms.checked_mul(1_000).ok_or(EditorModelError::Overflow)?).map_err(|_| EditorModelError::Overflow)?;
        let tick = tick_from_microseconds(total_us)?;
        Ok(rate.sane().frame_at(tick))
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn audio_scrub_maps_waveform_and_timecode_without_video_frames() {
        let mut scrub = AudioScrubState::new(AudioScrubMode::Alignment, 10_000_000).expect("valid audio");
        assert_eq!(scrub.seek_from_waveform(25.0, 100.0).expect("waveform seek"), 2_500_000);
        assert_eq!(scrub.waveform_bucket(2_500_000, 100).expect("bucket"), 25);
        assert_eq!(scrub.time_at_waveform_bucket(25, 100).expect("bucket time"), 2_500_000);
        assert_eq!(scrub.timecode().expect("timecode"), ScrubTimecode { hours: 0, minutes: 0, seconds: 2, milliseconds: 500 });
        assert_eq!(scrub.timecode().expect("timecode").frame_number(FrameRate::FPS_30).expect("frame"), 75);
    }

    #[test]
    fn audio_scrub_clamps_extreme_seek_and_rejects_bad_waveform_input() {
        let mut scrub = AudioScrubState::new(AudioScrubMode::Trimming, 1_000).expect("valid audio");
        assert_eq!(scrub.seek_microseconds(i64::MAX), 1_000);
        assert_eq!(scrub.seek_microseconds(i64::MIN), 0);
        assert!(scrub.seek_from_waveform(f64::NAN, 1.0).is_err());
        assert!(scrub.waveform_bucket(0, 0).is_err());
        assert!(AudioScrubState::new(AudioScrubMode::Trimming, i64::MAX).is_err());
    }
}
